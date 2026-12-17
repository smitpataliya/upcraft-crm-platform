package com.upcraft.crm.engagement.service.impl;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.common.exception.NotFoundException;
import com.upcraft.crm.common.util.ListQuerySupport;
import com.upcraft.crm.common.util.TextCleaner;
import com.upcraft.crm.engagement.dto.request.CancelFollowUpRequestDTO;
import com.upcraft.crm.engagement.dto.request.CompleteFollowUpRequestDTO;
import com.upcraft.crm.engagement.dto.request.CreateFollowUpRequestDTO;
import com.upcraft.crm.engagement.dto.request.RescheduleFollowUpRequestDTO;
import com.upcraft.crm.engagement.dto.request.UpdateFollowUpRequestDTO;
import com.upcraft.crm.engagement.dto.response.FollowUpResponseDTO;
import com.upcraft.crm.engagement.entity.FollowUpEntity;
import com.upcraft.crm.engagement.enums.EngagementEventType;
import com.upcraft.crm.engagement.enums.FollowUpStatus;
import com.upcraft.crm.engagement.repository.FollowUpRepository;
import com.upcraft.crm.engagement.service.FollowUpService;
import com.upcraft.crm.engagement.service.HistoryRecorder;

/**
 * Follow-ups on a parent record. A write runs in one transaction bound to the workspace: it locks the parent, checks
 * that the parent is open, checks the ids the request names, changes the follow-up, and writes the history line. The
 * history line is a fixed text; it never repeats what a person typed. A change from an outdated version is refused.
 */
@Service
public class FollowUpServiceImpl implements FollowUpService {

    public static final String MODE_LIST_CODE = "FOLLOW_UP_MODE";
    public static final String OUTCOME_LIST_CODE = "COMMUNICATION_OUTCOME";

    private static final String SORT_SCHEDULED_AT = "scheduledAt";
    private static final String CREATED_SUMMARY = "Follow-up scheduled";
    private static final String UPDATED_SUMMARY = "Follow-up changed";
    private static final String COMPLETED_SUMMARY = "Follow-up completed";
    private static final String RESCHEDULED_SUMMARY = "Follow-up rescheduled";
    private static final String CANCELLED_SUMMARY = "Follow-up cancelled";

    private final FollowUpRepository followUpRepository;
    private final EngagementParentResolver engagementParentResolver;
    private final EngagementReferenceChecker engagementReferenceChecker;
    private final EngagementContactLinkWriter engagementContactLinkWriter;
    private final EngagementResponseAssembler engagementResponseAssembler;
    private final HistoryRecorder historyRecorder;
    private final FollowUpCreationSupport followUpCreationSupport;
    private final Clock applicationClock;
    private final TransactionTemplate readOnlyTransactionTemplate;
    private final TransactionTemplate writeTransactionTemplate;

    /**
     * Creates the service.
     *
     * @param followUpRepository reads and writes follow-ups
     * @param engagementParentResolver checks the parent
     * @param engagementReferenceChecker checks list items and people
     * @param engagementContactLinkWriter keeps the contacts of a follow-up
     * @param engagementResponseAssembler builds response DTOs
     * @param historyRecorder writes the history line
     * @param followUpCreationSupport checks the limit and builds new follow-ups
     * @param applicationClock the application clock
     * @param platformTransactionManager the tenant-aware transaction manager
     */
    public FollowUpServiceImpl(FollowUpRepository followUpRepository,
            EngagementParentResolver engagementParentResolver, EngagementReferenceChecker engagementReferenceChecker,
            EngagementContactLinkWriter engagementContactLinkWriter,
            EngagementResponseAssembler engagementResponseAssembler, HistoryRecorder historyRecorder,
            FollowUpCreationSupport followUpCreationSupport, Clock applicationClock,
            PlatformTransactionManager platformTransactionManager) {
        this.followUpRepository = followUpRepository;
        this.engagementParentResolver = engagementParentResolver;
        this.engagementReferenceChecker = engagementReferenceChecker;
        this.engagementContactLinkWriter = engagementContactLinkWriter;
        this.engagementResponseAssembler = engagementResponseAssembler;
        this.historyRecorder = historyRecorder;
        this.followUpCreationSupport = followUpCreationSupport;
        this.applicationClock = applicationClock;
        this.readOnlyTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.readOnlyTransactionTemplate.setReadOnly(true);
        this.writeTransactionTemplate = new TransactionTemplate(platformTransactionManager);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public FollowUpResponseDTO createFollowUp(String parentType, UUID parentId,
            CreateFollowUpRequestDTO createFollowUpRequestDTO, UUID actorUserId, UUID tenantId) {
        return runWrite(() -> {
            engagementParentResolver.requireOpenParentForWrite(parentType, parentId, tenantId);
            followUpCreationSupport.assertWithinLimit(parentType, parentId);
            UUID assigneeUserId = createFollowUpRequestDTO.assigneeUserId() == null ? actorUserId
                    : createFollowUpRequestDTO.assigneeUserId();
            engagementReferenceChecker.requireActiveItem(MODE_LIST_CODE, createFollowUpRequestDTO.modeItemId());
            engagementReferenceChecker.requireActiveMember(assigneeUserId);
            FollowUpEntity followUpEntity = followUpCreationSupport.newFollowUp(parentType, parentId,
                    createFollowUpRequestDTO.subject(),
                    createFollowUpRequestDTO.description(), createFollowUpRequestDTO.modeItemId(),
                    createFollowUpRequestDTO.scheduledAt(), assigneeUserId);
            FollowUpEntity savedFollowUp = followUpRepository.saveAndFlush(followUpEntity);
            engagementContactLinkWriter.syncFollowUpContacts(savedFollowUp.getId(),
                    createFollowUpRequestDTO.contactIds(), actorUserId);
            record(savedFollowUp, EngagementEventType.FOLLOW_UP_CREATED, CREATED_SUMMARY, actorUserId);
            return toResponse(savedFollowUp);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public PageResponseDTO<FollowUpResponseDTO> listFollowUps(String parentType, UUID parentId, int page, int size) {
        Pageable pageable = ListQuerySupport.buildPageable(page, size, null, null,
                Map.of(SORT_SCHEDULED_AT, SORT_SCHEDULED_AT), SORT_SCHEDULED_AT, Sort.Direction.DESC);
        Pageable stablePageable = PageRequest.of(pageable.getPageNumber(),
                pageable.getPageSize(), pageable.getSort().and(Sort.by(Sort.Direction.DESC, "id")));
        return readOnlyTransactionTemplate.execute(transactionStatus -> {
            engagementParentResolver.requireParent(parentType, parentId);
            Page<FollowUpEntity> foundPage = followUpRepository.findByParentTypeAndParentId(parentType, parentId,
                    stablePageable);
            return PageResponseDTO.of(foundPage,
                    engagementResponseAssembler.toFollowUpResponses(foundPage.getContent()));
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public FollowUpResponseDTO updateFollowUp(String parentType, UUID parentId, UUID followUpId,
            UpdateFollowUpRequestDTO updateFollowUpRequestDTO, UUID actorUserId, UUID tenantId) {
        return runWrite(() -> {
            FollowUpEntity followUpEntity = lockAndLoadOpenFollowUp(parentType, parentId, followUpId, tenantId,
                    updateFollowUpRequestDTO.version());
            engagementReferenceChecker.requireActiveItemIfChanged(MODE_LIST_CODE,
                    updateFollowUpRequestDTO.modeItemId(), followUpEntity.getModeItemId());
            if (!updateFollowUpRequestDTO.assigneeUserId().equals(followUpEntity.getAssigneeUserId())) {
                engagementReferenceChecker.requireActiveMember(updateFollowUpRequestDTO.assigneeUserId());
            }
            followUpEntity.setSubject(TextCleaner.required(updateFollowUpRequestDTO.subject()));
            followUpEntity.setDescription(TextCleaner.optional(updateFollowUpRequestDTO.description()));
            followUpEntity.setModeItemId(updateFollowUpRequestDTO.modeItemId());
            followUpEntity.setAssigneeUserId(updateFollowUpRequestDTO.assigneeUserId());
            FollowUpEntity savedFollowUp = followUpRepository.saveAndFlush(followUpEntity);
            engagementContactLinkWriter.syncFollowUpContacts(savedFollowUp.getId(),
                    updateFollowUpRequestDTO.contactIds(), actorUserId);
            record(savedFollowUp, EngagementEventType.FOLLOW_UP_UPDATED, UPDATED_SUMMARY, actorUserId);
            return toResponse(savedFollowUp);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public FollowUpResponseDTO completeFollowUp(String parentType, UUID parentId, UUID followUpId,
            CompleteFollowUpRequestDTO completeFollowUpRequestDTO, UUID actorUserId, UUID tenantId) {
        return runWrite(() -> {
            FollowUpEntity followUpEntity = lockAndLoadOpenFollowUp(parentType, parentId, followUpId, tenantId,
                    completeFollowUpRequestDTO.version());
            engagementReferenceChecker.requireActiveItem(OUTCOME_LIST_CODE,
                    completeFollowUpRequestDTO.outcomeItemId());
            followUpEntity.setFollowUpStatus(FollowUpStatus.COMPLETED);
            followUpEntity.setOutcomeItemId(completeFollowUpRequestDTO.outcomeItemId());
            followUpEntity.setCompletedAt(now());
            followUpEntity.setCompletedByUserId(actorUserId);
            followUpEntity.setCompletionNote(TextCleaner.optional(completeFollowUpRequestDTO.completionNote()));
            FollowUpEntity savedFollowUp = followUpRepository.saveAndFlush(followUpEntity);
            record(savedFollowUp, EngagementEventType.FOLLOW_UP_COMPLETED, COMPLETED_SUMMARY, actorUserId);
            return toResponse(savedFollowUp);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public FollowUpResponseDTO rescheduleFollowUp(String parentType, UUID parentId, UUID followUpId,
            RescheduleFollowUpRequestDTO rescheduleFollowUpRequestDTO, UUID actorUserId, UUID tenantId) {
        return runWrite(() -> {
            FollowUpEntity oldFollowUp = lockAndLoadOpenFollowUp(parentType, parentId, followUpId, tenantId,
                    rescheduleFollowUpRequestDTO.version());
            followUpCreationSupport.assertWithinLimit(parentType, parentId);
            oldFollowUp.setFollowUpStatus(FollowUpStatus.RESCHEDULED);
            followUpRepository.saveAndFlush(oldFollowUp);
            FollowUpEntity newFollowUp = followUpCreationSupport.newFollowUp(parentType, parentId,
                    oldFollowUp.getSubject(),
                    oldFollowUp.getDescription(), oldFollowUp.getModeItemId(),
                    rescheduleFollowUpRequestDTO.scheduledAt(), oldFollowUp.getAssigneeUserId());
            newFollowUp.setPreviousFollowUpId(oldFollowUp.getId());
            FollowUpEntity savedFollowUp = followUpRepository.saveAndFlush(newFollowUp);
            engagementContactLinkWriter.copyFollowUpContacts(oldFollowUp.getId(), savedFollowUp.getId());
            record(savedFollowUp, EngagementEventType.FOLLOW_UP_RESCHEDULED, RESCHEDULED_SUMMARY, actorUserId);
            return toResponse(savedFollowUp);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public FollowUpResponseDTO cancelFollowUp(String parentType, UUID parentId, UUID followUpId,
            CancelFollowUpRequestDTO cancelFollowUpRequestDTO, UUID actorUserId, UUID tenantId) {
        return runWrite(() -> {
            FollowUpEntity followUpEntity = lockAndLoadOpenFollowUp(parentType, parentId, followUpId, tenantId,
                    cancelFollowUpRequestDTO.version());
            followUpEntity.setFollowUpStatus(FollowUpStatus.CANCELLED);
            FollowUpEntity savedFollowUp = followUpRepository.saveAndFlush(followUpEntity);
            record(savedFollowUp, EngagementEventType.FOLLOW_UP_CANCELLED, CANCELLED_SUMMARY, actorUserId);
            return toResponse(savedFollowUp);
        });
    }

    /**
     * Runs a change in one write transaction and turns a lost race on the version into the same 409 as a stale
     * version.
     */
    private FollowUpResponseDTO runWrite(Supplier<FollowUpResponseDTO> change) {
        try {
            return writeTransactionTemplate.execute(transactionStatus -> change.get());
        } catch (ObjectOptimisticLockingFailureException lostRace) {
            throw new ConflictException(ErrorCode.ENGAGEMENT_VERSION_CONFLICT, "Follow-up changed concurrently");
        }
    }

    /**
     * Locks the parent, loads the follow-up through that parent, and requires the version the editor loaded and a
     * follow-up that is still open.
     */
    private FollowUpEntity lockAndLoadOpenFollowUp(String parentType, UUID parentId, UUID followUpId, UUID tenantId,
            Long requestedVersion) {
        engagementParentResolver.requireOpenParentForWrite(parentType, parentId, tenantId);
        FollowUpEntity followUpEntity = followUpRepository
                .findByIdAndParentTypeAndParentId(followUpId, parentType, parentId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.RESOURCE_NOT_FOUND,
                        "No such follow-up. followUpId=" + followUpId));
        if (requestedVersion == null || followUpEntity.getVersion() != requestedVersion) {
            throw new ConflictException(ErrorCode.ENGAGEMENT_VERSION_CONFLICT,
                    "Follow-up version is outdated. followUpId=" + followUpId);
        }
        if (followUpEntity.getFollowUpStatus() != FollowUpStatus.SCHEDULED) {
            throw new ConflictException(ErrorCode.ENGAGEMENT_FOLLOW_UP_NOT_OPEN,
                    "Follow-up is not open. followUpId=" + followUpId);
        }
        return followUpEntity;
    }

    /**
     * Writes the history line of a follow-up change; the line points at the follow-up.
     */
    private void record(FollowUpEntity followUpEntity, EngagementEventType eventType, String summary,
            UUID actorUserId) {
        historyRecorder.record(followUpEntity.getParentType(), followUpEntity.getParentId(), eventType.name(), summary,
                followUpEntity.getId(), actorUserId);
    }

    /**
     * Builds the response of one follow-up.
     */
    private FollowUpResponseDTO toResponse(FollowUpEntity followUpEntity) {
        List<FollowUpResponseDTO> responses = engagementResponseAssembler.toFollowUpResponses(List.of(followUpEntity));
        return responses.get(0);
    }

    /**
     * Reads the clock at the precision the database stores.
     */
    private Instant now() {
        return applicationClock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
