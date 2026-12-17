package com.upcraft.crm.inquiry.service.impl;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.upcraft.crm.audit.enums.AuditAction;
import com.upcraft.crm.audit.enums.AuditEntityType;
import com.upcraft.crm.audit.service.AuditLogService;
import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.BadRequestException;
import com.upcraft.crm.common.util.TextCleaner;
import com.upcraft.crm.engagement.dto.request.CreateAssignmentRequestDTO;
import com.upcraft.crm.engagement.service.AssignmentService;
import com.upcraft.crm.engagement.service.EngagementParentLocker;
import com.upcraft.crm.engagement.service.HistoryRecorder;
import com.upcraft.crm.inquiry.InquiryConstants;
import com.upcraft.crm.inquiry.dto.request.ChangeInquiryStatusRequestDTO;
import com.upcraft.crm.inquiry.dto.request.CloseInquiryRequestDTO;
import com.upcraft.crm.inquiry.dto.response.InquiryResponseDTO;
import com.upcraft.crm.inquiry.entity.InquiryEntity;
import com.upcraft.crm.inquiry.enums.InquiryEventType;
import com.upcraft.crm.inquiry.repository.InquiryRepository;
import com.upcraft.crm.inquiry.service.InquiryWorkflowService;
import com.upcraft.crm.master.service.MasterItemReference;
import com.upcraft.crm.master.service.MasterItemReferenceService;

/**
 * The status flow of an inquiry. Every move takes the engagement engine's parent lock first (so a note or follow-up
 * cannot be added while the inquiry is being closed), refuses a closed inquiry, and stores the change, its history line
 * and its audit entry in one transaction. The audit entry holds status codes and ids, never the requester's details.
 */
@Service
public class InquiryWorkflowServiceImpl implements InquiryWorkflowService {

    private static final String STATUS_CHANGED_SUMMARY = "Status changed";
    private static final String CLOSED_SUMMARY = "Inquiry closed";

    private final InquiryRepository inquiryRepository;
    private final InquiryTransactionRunner inquiryTransactionRunner;
    private final InquiryRecordGuard inquiryRecordGuard;
    private final InquiryStatusResolver inquiryStatusResolver;
    private final InquiryResponseAssembler inquiryResponseAssembler;
    private final MasterItemReferenceService masterItemReferenceService;
    private final AssignmentService assignmentService;
    private final EngagementParentLocker engagementParentLocker;
    private final HistoryRecorder historyRecorder;
    private final AuditLogService auditLogService;
    private final Clock applicationClock;

    /**
     * Creates the service.
     *
     * @param inquiryRepository reads and writes inquiries
     * @param inquiryTransactionRunner runs work in a workspace transaction
     * @param inquiryRecordGuard checks existence, version and closed state
     * @param inquiryStatusResolver finds status items and their group
     * @param inquiryResponseAssembler converts rows to response DTOs
     * @param masterItemReferenceService checks the status a person chose
     * @param assignmentService stores the assignment (the engine's own service)
     * @param engagementParentLocker takes the parent lock of the engine
     * @param historyRecorder writes the history lines
     * @param auditLogService records every change
     * @param applicationClock the application clock
     */
    public InquiryWorkflowServiceImpl(InquiryRepository inquiryRepository,
            InquiryTransactionRunner inquiryTransactionRunner, InquiryRecordGuard inquiryRecordGuard,
            InquiryStatusResolver inquiryStatusResolver, InquiryResponseAssembler inquiryResponseAssembler,
            MasterItemReferenceService masterItemReferenceService, AssignmentService assignmentService,
            EngagementParentLocker engagementParentLocker, HistoryRecorder historyRecorder,
            AuditLogService auditLogService, Clock applicationClock) {
        this.inquiryRepository = inquiryRepository;
        this.inquiryTransactionRunner = inquiryTransactionRunner;
        this.inquiryRecordGuard = inquiryRecordGuard;
        this.inquiryStatusResolver = inquiryStatusResolver;
        this.inquiryResponseAssembler = inquiryResponseAssembler;
        this.masterItemReferenceService = masterItemReferenceService;
        this.assignmentService = assignmentService;
        this.engagementParentLocker = engagementParentLocker;
        this.historyRecorder = historyRecorder;
        this.auditLogService = auditLogService;
        this.applicationClock = applicationClock;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public InquiryResponseDTO changeStatus(UUID inquiryId, ChangeInquiryStatusRequestDTO changeInquiryStatusRequestDTO,
            UUID actorUserId, UUID tenantId) {
        return inquiryTransactionRunner.runWrite(() -> {
            engagementParentLocker.lockParent(InquiryConstants.PARENT_TYPE, inquiryId, tenantId);
            InquiryEntity inquiryEntity = inquiryRecordGuard.requireInquiry(inquiryId);
            inquiryRecordGuard.assertCurrentVersion(inquiryEntity, changeInquiryStatusRequestDTO.version());
            inquiryRecordGuard.assertNotClosed(inquiryEntity);
            MasterItemReference chosenStatus = requireStatusChosenByHand(changeInquiryStatusRequestDTO.statusItemId());
            if (chosenStatus.id().equals(inquiryEntity.getStatusItemId())) {
                return inquiryResponseAssembler.toResponse(inquiryEntity);
            }
            return moveToStatus(inquiryEntity, chosenStatus, actorUserId, tenantId);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public InquiryResponseDTO assignInquiry(UUID inquiryId, CreateAssignmentRequestDTO createAssignmentRequestDTO,
            UUID actorUserId, UUID tenantId) {
        return inquiryTransactionRunner.runWrite(() -> {
            // The engine's service joins this transaction: it takes the parent lock, refuses a closed inquiry and an
            // invalid person, stores the assignment and its history line. A failure below undoes all of it.
            assignmentService.assign(InquiryConstants.PARENT_TYPE, inquiryId, createAssignmentRequestDTO,
                    actorUserId, tenantId);
            InquiryEntity inquiryEntity = inquiryRecordGuard.requireInquiry(inquiryId);
            auditLogService.record(tenantId, actorUserId, AuditAction.INQUIRY_ASSIGNED, AuditEntityType.INQUIRY,
                    inquiryId, Map.of("assigneeUserId", createAssignmentRequestDTO.assigneeUserId().toString()));
            if (InquiryConstants.CATEGORY_OPEN.equals(
                    inquiryStatusResolver.requireStatus(inquiryEntity.getStatusItemId()).category())) {
                return moveToStatus(inquiryEntity,
                        inquiryStatusResolver.requireSystemStatus(InquiryConstants.STATUS_CODE_ASSIGNED),
                        actorUserId, tenantId);
            }
            return inquiryResponseAssembler.toResponse(inquiryEntity);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public InquiryResponseDTO closeInquiry(UUID inquiryId, CloseInquiryRequestDTO closeInquiryRequestDTO,
            UUID actorUserId, UUID tenantId) {
        return inquiryTransactionRunner.runWrite(() -> {
            engagementParentLocker.lockParent(InquiryConstants.PARENT_TYPE, inquiryId, tenantId);
            InquiryEntity inquiryEntity = inquiryRecordGuard.requireInquiry(inquiryId);
            inquiryRecordGuard.assertCurrentVersion(inquiryEntity, closeInquiryRequestDTO.version());
            inquiryRecordGuard.assertNotClosed(inquiryEntity);
            MasterItemReference closedStatus = inquiryStatusResolver
                    .requireSystemStatus(InquiryConstants.STATUS_CODE_CLOSED);
            inquiryEntity.setStatusItemId(closedStatus.id());
            inquiryEntity.setClosedAt(applicationClock.instant());
            inquiryEntity.setClosedByUserId(actorUserId);
            inquiryEntity.setClosedReason(TextCleaner.required(closeInquiryRequestDTO.reason()));
            InquiryEntity savedInquiry = inquiryRepository.saveAndFlush(inquiryEntity);
            historyRecorder.record(InquiryConstants.PARENT_TYPE, inquiryId, InquiryEventType.INQUIRY_CLOSED.name(),
                    CLOSED_SUMMARY, closedStatus.id(), actorUserId);
            auditLogService.record(tenantId, actorUserId, AuditAction.INQUIRY_CLOSED, AuditEntityType.INQUIRY,
                    inquiryId, Map.of("status", closedStatus.code()));
            return inquiryResponseAssembler.toResponse(savedInquiry);
        });
    }

    /**
     * Finds the status a person chose and checks that it may be chosen by hand: it is an active item of the status
     * list and belongs to the ACTIVE group. NEW, ASSIGNED-by-assigning, CLOSED and CONVERTED are set by the flow.
     */
    private MasterItemReference requireStatusChosenByHand(UUID statusItemId) {
        MasterItemReference chosenStatus = masterItemReferenceService
                .findActiveItem(InquiryConstants.STATUS_LIST_CODE, statusItemId)
                .orElseThrow(() -> new BadRequestException(ErrorCode.INQUIRY_MASTER_ITEM_INVALID,
                        "Status is not an active item. statusItemId=" + statusItemId));
        if (!InquiryConstants.CATEGORY_ACTIVE.equals(chosenStatus.category())) {
            throw new BadRequestException(ErrorCode.INQUIRY_STATUS_NOT_ALLOWED,
                    "Status cannot be chosen by hand. statusItemId=" + statusItemId);
        }
        return chosenStatus;
    }

    /**
     * Stores a status change with its history line and audit entry.
     */
    private InquiryResponseDTO moveToStatus(InquiryEntity inquiryEntity, MasterItemReference targetStatus,
            UUID actorUserId, UUID tenantId) {
        MasterItemReference previousStatus = inquiryStatusResolver.requireStatus(inquiryEntity.getStatusItemId());
        inquiryEntity.setStatusItemId(targetStatus.id());
        InquiryEntity savedInquiry = inquiryRepository.saveAndFlush(inquiryEntity);
        historyRecorder.record(InquiryConstants.PARENT_TYPE, savedInquiry.getId(),
                InquiryEventType.INQUIRY_STATUS_CHANGED.name(), STATUS_CHANGED_SUMMARY, targetStatus.id(),
                actorUserId);
        auditLogService.record(tenantId, actorUserId, AuditAction.INQUIRY_STATUS_CHANGED, AuditEntityType.INQUIRY,
                savedInquiry.getId(), Map.of("from", previousStatus.code(), "to", targetStatus.code()));
        return inquiryResponseAssembler.toResponse(savedInquiry);
    }
}
