package com.upcraft.crm.engagement.service.impl;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.enums.RecordStatus;
import com.upcraft.crm.common.exception.BadRequestException;
import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.common.exception.NotFoundException;
import com.upcraft.crm.engagement.config.CrmEngagementProperties;
import com.upcraft.crm.engagement.dto.request.CreateAssignmentRequestDTO;
import com.upcraft.crm.engagement.dto.response.AssignmentResponseDTO;
import com.upcraft.crm.engagement.entity.AssignmentEntity;
import com.upcraft.crm.engagement.enums.EngagementEventType;
import com.upcraft.crm.engagement.mapper.EngagementMapper;
import com.upcraft.crm.engagement.repository.AssignmentRepository;
import com.upcraft.crm.engagement.service.AssignmentService;
import com.upcraft.crm.engagement.service.HistoryRecorder;
import com.upcraft.crm.iam.service.MemberReferenceService;

/**
 * Responsible persons of a parent record. A write runs in one transaction bound to the workspace: it locks the parent,
 * checks that the parent is open, stores or removes the assignment and writes the history line. The history line names
 * the person by account id only.
 */
@Service
public class AssignmentServiceImpl implements AssignmentService {

    private static final String ASSIGNEE_ADDED_SUMMARY = "Person assigned";
    private static final String ASSIGNEE_REMOVED_SUMMARY = "Person removed";

    private final AssignmentRepository assignmentRepository;
    private final EngagementParentResolver engagementParentResolver;
    private final MemberReferenceService memberReferenceService;
    private final HistoryRecorder historyRecorder;
    private final EngagementMapper engagementMapper;
    private final CrmEngagementProperties crmEngagementProperties;
    private final Clock applicationClock;
    private final TransactionTemplate readOnlyTransactionTemplate;
    private final TransactionTemplate writeTransactionTemplate;

    /**
     * Creates the service.
     *
     * @param assignmentRepository reads and writes assignments
     * @param engagementParentResolver checks the parent
     * @param memberReferenceService checks that a person is an active member
     * @param historyRecorder writes the history line
     * @param engagementMapper converts rows to response DTOs
     * @param crmEngagementProperties holds the limit of assignees per parent
     * @param applicationClock the application clock
     * @param platformTransactionManager the tenant-aware transaction manager
     */
    public AssignmentServiceImpl(AssignmentRepository assignmentRepository,
            EngagementParentResolver engagementParentResolver, MemberReferenceService memberReferenceService,
            HistoryRecorder historyRecorder, EngagementMapper engagementMapper,
            CrmEngagementProperties crmEngagementProperties, Clock applicationClock,
            PlatformTransactionManager platformTransactionManager) {
        this.assignmentRepository = assignmentRepository;
        this.engagementParentResolver = engagementParentResolver;
        this.memberReferenceService = memberReferenceService;
        this.historyRecorder = historyRecorder;
        this.engagementMapper = engagementMapper;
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
    public AssignmentResponseDTO assign(String parentType, UUID parentId,
            CreateAssignmentRequestDTO createAssignmentRequestDTO, UUID actorUserId, UUID tenantId) {
        return writeTransactionTemplate.execute(transactionStatus -> {
            engagementParentResolver.requireOpenParentForWrite(parentType, parentId, tenantId);
            UUID assigneeUserId = createAssignmentRequestDTO.assigneeUserId();
            assertAssignable(parentType, parentId, assigneeUserId);
            AssignmentEntity assignmentEntity = new AssignmentEntity();
            assignmentEntity.setParentType(parentType);
            assignmentEntity.setParentId(parentId);
            assignmentEntity.setAssigneeUserId(assigneeUserId);
            AssignmentEntity savedAssignment = assignmentRepository.saveAndFlush(assignmentEntity);
            historyRecorder.record(parentType, parentId, EngagementEventType.ASSIGNEE_ADDED.name(),
                    ASSIGNEE_ADDED_SUMMARY, assigneeUserId, actorUserId);
            return engagementMapper.toAssignmentResponse(savedAssignment);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void unassign(String parentType, UUID parentId, UUID assignmentId, UUID actorUserId, UUID tenantId) {
        writeTransactionTemplate.executeWithoutResult(transactionStatus -> {
            engagementParentResolver.requireOpenParentForWrite(parentType, parentId, tenantId);
            AssignmentEntity assignmentEntity = assignmentRepository
                    .findByIdAndParentTypeAndParentId(assignmentId, parentType, parentId)
                    .orElseThrow(() -> new NotFoundException(ErrorCode.RESOURCE_NOT_FOUND,
                            "No such assignment. assignmentId=" + assignmentId));
            assignmentEntity.setStatus(RecordStatus.DELETED);
            assignmentEntity.setDeletedAt(applicationClock.instant());
            assignmentEntity.setDeletedBy(actorUserId.toString());
            assignmentRepository.saveAndFlush(assignmentEntity);
            historyRecorder.record(parentType, parentId, EngagementEventType.ASSIGNEE_REMOVED.name(),
                    ASSIGNEE_REMOVED_SUMMARY, assignmentEntity.getAssigneeUserId(), actorUserId);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<AssignmentResponseDTO> listAssignments(String parentType, UUID parentId) {
        return readOnlyTransactionTemplate.execute(transactionStatus -> {
            engagementParentResolver.requireParent(parentType, parentId);
            return assignmentRepository.findByParentTypeAndParentIdOrderByCreatedAtAscIdAsc(parentType, parentId)
                    .stream().map(engagementMapper::toAssignmentResponse).toList();
        });
    }

    /**
     * Refuses a person who is not an active member here, who is already assigned, or a parent that already has the
     * most assignees allowed. Runs under the parent's lock, so two requests cannot both pass the checks.
     */
    private void assertAssignable(String parentType, UUID parentId, UUID assigneeUserId) {
        if (!memberReferenceService.isActiveMember(assigneeUserId)) {
            throw new BadRequestException(ErrorCode.ENGAGEMENT_ASSIGNEE_INVALID,
                    "Assignee is not an active member. assigneeUserId=" + assigneeUserId);
        }
        if (assignmentRepository.existsByParentTypeAndParentIdAndAssigneeUserId(parentType, parentId,
                assigneeUserId)) {
            throw new ConflictException(ErrorCode.ENGAGEMENT_ASSIGNEE_ALREADY_ASSIGNED,
                    "Assignee already assigned. assigneeUserId=" + assigneeUserId);
        }
        if (assignmentRepository.countByParentTypeAndParentId(parentType, parentId)
                >= crmEngagementProperties.maxAssigneesPerParent()) {
            throw new ConflictException(ErrorCode.ENGAGEMENT_LIMIT_REACHED,
                    "Assignee limit reached. parentType=" + parentType + ", parentId=" + parentId);
        }
    }
}
