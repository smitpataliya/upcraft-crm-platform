package com.upcraft.crm.engagement.service.impl;

import java.time.Clock;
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
import com.upcraft.crm.common.enums.RecordStatus;
import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.common.exception.NotFoundException;
import com.upcraft.crm.common.util.ListQuerySupport;
import com.upcraft.crm.common.util.TextCleaner;
import com.upcraft.crm.engagement.config.CrmEngagementProperties;
import com.upcraft.crm.engagement.dto.request.CreateCommunicationRequestDTO;
import com.upcraft.crm.engagement.dto.request.UpdateCommunicationRequestDTO;
import com.upcraft.crm.engagement.dto.response.CommunicationResponseDTO;
import com.upcraft.crm.engagement.entity.CommunicationLogEntity;
import com.upcraft.crm.engagement.enums.EngagementEventType;
import com.upcraft.crm.engagement.repository.CommunicationLogRepository;
import com.upcraft.crm.engagement.repository.FollowUpRepository;
import com.upcraft.crm.engagement.service.CommunicationLogService;
import com.upcraft.crm.engagement.service.HistoryRecorder;

/**
 * Logged conversations on a parent record. A write runs in one transaction bound to the workspace: it locks the parent,
 * checks that the parent is open, checks the ids the request names, changes the conversation, and writes the history
 * line. The history line is a fixed text; it never repeats what a person typed. A change from an outdated version is
 * refused.
 */
@Service
public class CommunicationLogServiceImpl implements CommunicationLogService {

    public static final String TYPE_LIST_CODE = "COMMUNICATION_TYPE";
    public static final String OUTCOME_LIST_CODE = "COMMUNICATION_OUTCOME";

    private static final String SORT_STARTED_AT = "startedAt";
    private static final String LOGGED_SUMMARY = "Conversation logged";
    private static final String UPDATED_SUMMARY = "Conversation changed";
    private static final String REMOVED_SUMMARY = "Conversation removed";

    private final CommunicationLogRepository communicationLogRepository;
    private final FollowUpRepository followUpRepository;
    private final EngagementParentResolver engagementParentResolver;
    private final EngagementReferenceChecker engagementReferenceChecker;
    private final EngagementContactLinkWriter engagementContactLinkWriter;
    private final EngagementResponseAssembler engagementResponseAssembler;
    private final HistoryRecorder historyRecorder;
    private final CrmEngagementProperties crmEngagementProperties;
    private final Clock applicationClock;
    private final TransactionTemplate readOnlyTransactionTemplate;
    private final TransactionTemplate writeTransactionTemplate;

    /**
     * Creates the service.
     *
     * @param communicationLogRepository reads and writes conversations
     * @param followUpRepository finds the follow-up a conversation belongs to
     * @param engagementParentResolver checks the parent
     * @param engagementReferenceChecker checks list items
     * @param engagementContactLinkWriter keeps the contacts of a conversation
     * @param engagementResponseAssembler builds response DTOs
     * @param historyRecorder writes the history line
     * @param crmEngagementProperties holds the limit of conversations per parent
     * @param applicationClock the application clock
     * @param platformTransactionManager the tenant-aware transaction manager
     */
    public CommunicationLogServiceImpl(CommunicationLogRepository communicationLogRepository,
            FollowUpRepository followUpRepository, EngagementParentResolver engagementParentResolver,
            EngagementReferenceChecker engagementReferenceChecker,
            EngagementContactLinkWriter engagementContactLinkWriter,
            EngagementResponseAssembler engagementResponseAssembler, HistoryRecorder historyRecorder,
            CrmEngagementProperties crmEngagementProperties, Clock applicationClock,
            PlatformTransactionManager platformTransactionManager) {
        this.communicationLogRepository = communicationLogRepository;
        this.followUpRepository = followUpRepository;
        this.engagementParentResolver = engagementParentResolver;
        this.engagementReferenceChecker = engagementReferenceChecker;
        this.engagementContactLinkWriter = engagementContactLinkWriter;
        this.engagementResponseAssembler = engagementResponseAssembler;
        this.historyRecorder = historyRecorder;
        this.crmEngagementProperties = crmEngagementProperties;
        this.applicationClock = applicationClock;
        this.readOnlyTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.readOnlyTransactionTemplate.setReadOnly(true);
        this.writeTransactionTemplate = new TransactionTemplate(platformTransactionManager);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public CommunicationResponseDTO logCommunication(String parentType, UUID parentId,
            CreateCommunicationRequestDTO createCommunicationRequestDTO, UUID actorUserId, UUID tenantId) {
        return runWrite(() -> {
            engagementParentResolver.requireOpenParentForWrite(parentType, parentId, tenantId);
            assertWithinLimit(parentType, parentId);
            requireFollowUpOfParent(createCommunicationRequestDTO.followUpId(), parentType, parentId);
            engagementReferenceChecker.requireActiveItem(TYPE_LIST_CODE, createCommunicationRequestDTO.typeItemId());
            engagementReferenceChecker.requireOptionalActiveItemIfChanged(OUTCOME_LIST_CODE,
                    createCommunicationRequestDTO.outcomeItemId(), null);
            CommunicationLogEntity communicationLogEntity = newCommunication(parentType, parentId,
                    createCommunicationRequestDTO, actorUserId);
            CommunicationLogEntity savedLog = communicationLogRepository.saveAndFlush(communicationLogEntity);
            engagementContactLinkWriter.syncCommunicationContacts(savedLog.getId(),
                    createCommunicationRequestDTO.contactIds(), actorUserId);
            record(savedLog, EngagementEventType.COMMUNICATION_LOGGED, LOGGED_SUMMARY, actorUserId);
            return toResponse(savedLog);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public PageResponseDTO<CommunicationResponseDTO> listCommunications(String parentType, UUID parentId, int page,
            int size) {
        Pageable pageable = ListQuerySupport.buildPageable(page, size, null, null,
                Map.of(SORT_STARTED_AT, SORT_STARTED_AT), SORT_STARTED_AT, Sort.Direction.DESC);
        Pageable stablePageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                pageable.getSort().and(Sort.by(Sort.Direction.DESC, "id")));
        return readOnlyTransactionTemplate.execute(transactionStatus -> {
            engagementParentResolver.requireParent(parentType, parentId);
            Page<CommunicationLogEntity> foundPage = communicationLogRepository
                    .findByParentTypeAndParentId(parentType, parentId, stablePageable);
            return PageResponseDTO.of(foundPage,
                    engagementResponseAssembler.toCommunicationResponses(foundPage.getContent()));
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public CommunicationResponseDTO updateCommunication(String parentType, UUID parentId, UUID communicationLogId,
            UpdateCommunicationRequestDTO updateCommunicationRequestDTO, UUID actorUserId, UUID tenantId) {
        return runWrite(() -> {
            CommunicationLogEntity communicationLogEntity = lockAndLoad(parentType, parentId, communicationLogId,
                    tenantId, updateCommunicationRequestDTO.version());
            engagementReferenceChecker.requireActiveItemIfChanged(TYPE_LIST_CODE,
                    updateCommunicationRequestDTO.typeItemId(), communicationLogEntity.getTypeItemId());
            engagementReferenceChecker.requireOptionalActiveItemIfChanged(OUTCOME_LIST_CODE,
                    updateCommunicationRequestDTO.outcomeItemId(), communicationLogEntity.getOutcomeItemId());
            applyChanges(communicationLogEntity, updateCommunicationRequestDTO);
            CommunicationLogEntity savedLog = communicationLogRepository.saveAndFlush(communicationLogEntity);
            engagementContactLinkWriter.syncCommunicationContacts(savedLog.getId(),
                    updateCommunicationRequestDTO.contactIds(), actorUserId);
            record(savedLog, EngagementEventType.COMMUNICATION_UPDATED, UPDATED_SUMMARY, actorUserId);
            return toResponse(savedLog);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void removeCommunication(String parentType, UUID parentId, UUID communicationLogId, UUID actorUserId,
            UUID tenantId) {
        runWrite(() -> {
            engagementParentResolver.requireOpenParentForWrite(parentType, parentId, tenantId);
            CommunicationLogEntity communicationLogEntity = communicationLogRepository
                    .findByIdAndParentTypeAndParentId(communicationLogId, parentType, parentId)
                    .orElseThrow(() -> notFound(communicationLogId));
            communicationLogEntity.setStatus(RecordStatus.DELETED);
            communicationLogEntity.setDeletedAt(applicationClock.instant());
            communicationLogEntity.setDeletedBy(actorUserId.toString());
            communicationLogRepository.saveAndFlush(communicationLogEntity);
            record(communicationLogEntity, EngagementEventType.COMMUNICATION_REMOVED, REMOVED_SUMMARY, actorUserId);
            return null;
        });
    }

    /**
     * Runs a change in one write transaction and turns a lost race on the version into the same 409 as a stale
     * version.
     */
    private <ResultType> ResultType runWrite(Supplier<ResultType> change) {
        try {
            return writeTransactionTemplate.execute(transactionStatus -> change.get());
        } catch (ObjectOptimisticLockingFailureException lostRace) {
            throw new ConflictException(ErrorCode.ENGAGEMENT_VERSION_CONFLICT, "Conversation changed concurrently");
        }
    }

    /**
     * Locks the parent, loads the conversation through that parent, and requires the version the editor loaded.
     */
    private CommunicationLogEntity lockAndLoad(String parentType, UUID parentId, UUID communicationLogId,
            UUID tenantId, Long requestedVersion) {
        engagementParentResolver.requireOpenParentForWrite(parentType, parentId, tenantId);
        CommunicationLogEntity communicationLogEntity = communicationLogRepository
                .findByIdAndParentTypeAndParentId(communicationLogId, parentType, parentId)
                .orElseThrow(() -> notFound(communicationLogId));
        if (requestedVersion == null || communicationLogEntity.getVersion() != requestedVersion) {
            throw new ConflictException(ErrorCode.ENGAGEMENT_VERSION_CONFLICT,
                    "Conversation version is outdated. communicationLogId=" + communicationLogId);
        }
        return communicationLogEntity;
    }

    /**
     * Builds the "not found" answer for a conversation of this parent.
     */
    private NotFoundException notFound(UUID communicationLogId) {
        return new NotFoundException(ErrorCode.RESOURCE_NOT_FOUND,
                "No such conversation. communicationLogId=" + communicationLogId);
    }

    /**
     * Requires that a named follow-up exists under this very parent; a follow-up of another parent is "not found".
     */
    private void requireFollowUpOfParent(UUID followUpIdOrNull, String parentType, UUID parentId) {
        if (followUpIdOrNull != null && followUpRepository
                .findByIdAndParentTypeAndParentId(followUpIdOrNull, parentType, parentId).isEmpty()) {
            throw new NotFoundException(ErrorCode.RESOURCE_NOT_FOUND,
                    "No such follow-up. followUpId=" + followUpIdOrNull);
        }
    }

    /**
     * Refuses a new conversation when the parent already holds the most allowed. Runs under the parent's lock.
     */
    private void assertWithinLimit(String parentType, UUID parentId) {
        if (communicationLogRepository.countByParentTypeAndParentId(parentType, parentId)
                >= crmEngagementProperties.maxCommunicationsPerParent()) {
            throw new ConflictException(ErrorCode.ENGAGEMENT_LIMIT_REACHED,
                    "Conversation limit reached. parentType=" + parentType + ", parentId=" + parentId);
        }
    }

    /**
     * Builds a new conversation from cleaned text.
     */
    private CommunicationLogEntity newCommunication(String parentType, UUID parentId,
            CreateCommunicationRequestDTO createCommunicationRequestDTO, UUID actorUserId) {
        CommunicationLogEntity communicationLogEntity = new CommunicationLogEntity();
        communicationLogEntity.setParentType(parentType);
        communicationLogEntity.setParentId(parentId);
        communicationLogEntity.setTypeItemId(createCommunicationRequestDTO.typeItemId());
        communicationLogEntity.setDirection(createCommunicationRequestDTO.direction());
        communicationLogEntity.setSubject(TextCleaner.required(createCommunicationRequestDTO.subject()));
        communicationLogEntity.setAgenda(TextCleaner.optional(createCommunicationRequestDTO.agenda()));
        communicationLogEntity.setStartedAt(createCommunicationRequestDTO.startedAt());
        communicationLogEntity.setDurationMinutes(createCommunicationRequestDTO.durationMinutes());
        communicationLogEntity.setOutcomeItemId(createCommunicationRequestDTO.outcomeItemId());
        communicationLogEntity.setComment(TextCleaner.optional(createCommunicationRequestDTO.comment()));
        communicationLogEntity.setLoggedByUserId(actorUserId);
        communicationLogEntity.setFollowUpId(createCommunicationRequestDTO.followUpId());
        return communicationLogEntity;
    }

    /**
     * Copies the editable fields of an update request onto the stored conversation.
     */
    private void applyChanges(CommunicationLogEntity communicationLogEntity,
            UpdateCommunicationRequestDTO updateCommunicationRequestDTO) {
        communicationLogEntity.setTypeItemId(updateCommunicationRequestDTO.typeItemId());
        communicationLogEntity.setDirection(updateCommunicationRequestDTO.direction());
        communicationLogEntity.setSubject(TextCleaner.required(updateCommunicationRequestDTO.subject()));
        communicationLogEntity.setAgenda(TextCleaner.optional(updateCommunicationRequestDTO.agenda()));
        communicationLogEntity.setStartedAt(updateCommunicationRequestDTO.startedAt());
        communicationLogEntity.setDurationMinutes(updateCommunicationRequestDTO.durationMinutes());
        communicationLogEntity.setOutcomeItemId(updateCommunicationRequestDTO.outcomeItemId());
        communicationLogEntity.setComment(TextCleaner.optional(updateCommunicationRequestDTO.comment()));
    }

    /**
     * Writes the history line of a conversation change; the line points at the conversation.
     */
    private void record(CommunicationLogEntity communicationLogEntity, EngagementEventType eventType, String summary,
            UUID actorUserId) {
        historyRecorder.record(communicationLogEntity.getParentType(), communicationLogEntity.getParentId(),
                eventType.name(), summary, communicationLogEntity.getId(), actorUserId);
    }

    /**
     * Builds the response of one conversation.
     */
    private CommunicationResponseDTO toResponse(CommunicationLogEntity communicationLogEntity) {
        List<CommunicationResponseDTO> responses = engagementResponseAssembler
                .toCommunicationResponses(List.of(communicationLogEntity));
        return responses.get(0);
    }
}
