package com.upcraft.crm.inquiry.service.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import com.upcraft.crm.audit.enums.AuditAction;
import com.upcraft.crm.audit.enums.AuditEntityType;
import com.upcraft.crm.audit.service.AuditLogService;
import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.common.util.ListQuerySupport;
import com.upcraft.crm.common.util.TextCleaner;
import com.upcraft.crm.engagement.service.HistoryRecorder;
import com.upcraft.crm.inquiry.InquiryConstants;
import com.upcraft.crm.inquiry.dto.request.CreateInquiryRequestDTO;
import com.upcraft.crm.inquiry.dto.request.InquiryListQueryDTO;
import com.upcraft.crm.inquiry.dto.request.UpdateInquiryRequestDTO;
import com.upcraft.crm.inquiry.dto.response.InquiryResponseDTO;
import com.upcraft.crm.inquiry.dto.response.InquirySummaryResponseDTO;
import com.upcraft.crm.inquiry.entity.InquiryEntity;
import com.upcraft.crm.inquiry.enums.InquiryEventType;
import com.upcraft.crm.inquiry.enums.InquirySource;
import com.upcraft.crm.inquiry.repository.InquiryRepository;
import com.upcraft.crm.inquiry.service.InquiryService;
import com.upcraft.crm.master.service.MasterItemReference;

/**
 * Inquiry reading, manual entry and editing. Every write runs in one transaction bound to the workspace, is checked
 * against the version the editor loaded, and writes its history line and audit entry in the same transaction. The audit
 * entry names the fields that changed, never their values, and nothing here logs the requester's details.
 */
@Service
public class InquiryServiceImpl implements InquiryService {

    private static final String SORT_CREATED_AT = "createdAt";
    private static final String SORT_NUMBER = "number";
    private static final String SORT_REQUESTER_NAME = "requesterName";
    private static final Map<String, String> SORTABLE_PROPERTIES = Map.of(
            SORT_CREATED_AT, "createdAt", SORT_NUMBER, "number", SORT_REQUESTER_NAME, "requesterName");
    private static final String CREATED_SUMMARY = "Inquiry created";
    private static final String BUSINESS_LINKED_SUMMARY = "Business linked";
    private static final String BUSINESS_UNLINKED_SUMMARY = "Business unlinked";

    private final InquiryRepository inquiryRepository;
    private final InquiryTransactionRunner inquiryTransactionRunner;
    private final InquiryRecordGuard inquiryRecordGuard;
    private final InquiryReferenceValidator inquiryReferenceValidator;
    private final InquiryStatusResolver inquiryStatusResolver;
    private final InquiryNumberGenerator inquiryNumberGenerator;
    private final InquiryListFilterFactory inquiryListFilterFactory;
    private final InquiryResponseAssembler inquiryResponseAssembler;
    private final InquirySummaryBuilder inquirySummaryBuilder;
    private final HistoryRecorder historyRecorder;
    private final AuditLogService auditLogService;

    /**
     * Creates the service.
     *
     * @param inquiryRepository reads and writes inquiries
     * @param inquiryTransactionRunner runs work in a workspace transaction
     * @param inquiryRecordGuard checks existence, version and closed state
     * @param inquiryReferenceValidator checks the query type and business a request names
     * @param inquiryStatusResolver finds the system status a new inquiry starts with
     * @param inquiryNumberGenerator hands out the inquiry number
     * @param inquiryListFilterFactory builds the list condition
     * @param inquiryResponseAssembler converts rows to response DTOs
     * @param inquirySummaryBuilder builds the counts
     * @param historyRecorder writes the history lines
     * @param auditLogService records every change
     */
    public InquiryServiceImpl(InquiryRepository inquiryRepository, InquiryTransactionRunner inquiryTransactionRunner,
            InquiryRecordGuard inquiryRecordGuard, InquiryReferenceValidator inquiryReferenceValidator,
            InquiryStatusResolver inquiryStatusResolver, InquiryNumberGenerator inquiryNumberGenerator,
            InquiryListFilterFactory inquiryListFilterFactory, InquiryResponseAssembler inquiryResponseAssembler,
            InquirySummaryBuilder inquirySummaryBuilder, HistoryRecorder historyRecorder,
            AuditLogService auditLogService) {
        this.inquiryRepository = inquiryRepository;
        this.inquiryTransactionRunner = inquiryTransactionRunner;
        this.inquiryRecordGuard = inquiryRecordGuard;
        this.inquiryReferenceValidator = inquiryReferenceValidator;
        this.inquiryStatusResolver = inquiryStatusResolver;
        this.inquiryNumberGenerator = inquiryNumberGenerator;
        this.inquiryListFilterFactory = inquiryListFilterFactory;
        this.inquiryResponseAssembler = inquiryResponseAssembler;
        this.inquirySummaryBuilder = inquirySummaryBuilder;
        this.historyRecorder = historyRecorder;
        this.auditLogService = auditLogService;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public PageResponseDTO<InquiryResponseDTO> listInquiries(InquiryListQueryDTO inquiryListQueryDTO) {
        Pageable pageable = ListQuerySupport.buildPageable(inquiryListQueryDTO.page(), inquiryListQueryDTO.size(),
                inquiryListQueryDTO.sortBy(), inquiryListQueryDTO.sortDirection(), SORTABLE_PROPERTIES,
                SORT_CREATED_AT, Sort.Direction.DESC);
        return inquiryTransactionRunner.runReadOnly(() -> {
            Specification<InquiryEntity> filter = inquiryListFilterFactory.build(inquiryListQueryDTO);
            Page<InquiryEntity> foundPage = inquiryRepository.findAll(filter, pageable);
            return PageResponseDTO.of(foundPage, inquiryResponseAssembler.toResponses(foundPage.getContent()));
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public InquiryResponseDTO getInquiry(UUID inquiryId) {
        return inquiryTransactionRunner.runReadOnly(
                () -> inquiryResponseAssembler.toResponse(inquiryRecordGuard.requireInquiry(inquiryId)));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public InquirySummaryResponseDTO getSummary() {
        return inquiryTransactionRunner.runReadOnly(inquirySummaryBuilder::build);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public InquiryResponseDTO createInquiry(CreateInquiryRequestDTO createInquiryRequestDTO, UUID actorUserId,
            UUID tenantId) {
        return inquiryTransactionRunner.runWrite(() -> {
            // The references are checked before the number is taken, so a refused request takes none.
            MasterItemReference queryTypeItem = inquiryReferenceValidator
                    .requireActiveQueryType(createInquiryRequestDTO.queryTypeItemId());
            if (createInquiryRequestDTO.businessId() != null) {
                inquiryReferenceValidator.requireLinkableBusiness(createInquiryRequestDTO.businessId());
            }
            MasterItemReference newStatusItem = inquiryStatusResolver
                    .requireSystemStatus(InquiryConstants.STATUS_CODE_NEW);
            InquiryEntity inquiryEntity = buildNewInquiry(createInquiryRequestDTO, queryTypeItem, newStatusItem,
                    inquiryNumberGenerator.allocateNumber(tenantId));
            InquiryEntity savedInquiry = inquiryRepository.saveAndFlush(inquiryEntity);
            historyRecorder.record(InquiryConstants.PARENT_TYPE, savedInquiry.getId(),
                    InquiryEventType.INQUIRY_CREATED.name(), CREATED_SUMMARY, null, actorUserId);
            auditLogService.record(tenantId, actorUserId, AuditAction.INQUIRY_CREATED, AuditEntityType.INQUIRY,
                    savedInquiry.getId(), Map.of());
            return inquiryResponseAssembler.toResponse(savedInquiry);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public InquiryResponseDTO updateInquiry(UUID inquiryId, UpdateInquiryRequestDTO updateInquiryRequestDTO,
            UUID actorUserId, UUID tenantId) {
        return inquiryTransactionRunner.runWrite(() -> {
            InquiryEntity inquiryEntity = inquiryRecordGuard.requireInquiry(inquiryId);
            inquiryRecordGuard.assertCurrentVersion(inquiryEntity, updateInquiryRequestDTO.version());
            inquiryRecordGuard.assertNotClosed(inquiryEntity);
            List<String> changedFields = applyEditableFields(inquiryEntity, updateInquiryRequestDTO);
            if (changedFields.isEmpty()) {
                return inquiryResponseAssembler.toResponse(inquiryEntity);
            }
            InquiryEntity savedInquiry = inquiryRepository.saveAndFlush(inquiryEntity);
            if (changedFields.contains("businessId")) {
                recordBusinessLinkChange(savedInquiry, actorUserId);
            }
            auditLogService.record(tenantId, actorUserId, AuditAction.INQUIRY_UPDATED, AuditEntityType.INQUIRY,
                    inquiryId, Map.of("fields", changedFields));
            return inquiryResponseAssembler.toResponse(savedInquiry);
        });
    }

    /**
     * Builds a new inquiry row from a manual entry: cleaned text, the email in lower case, status NEW, source MANUAL.
     */
    private InquiryEntity buildNewInquiry(CreateInquiryRequestDTO createInquiryRequestDTO,
            MasterItemReference queryTypeItem, MasterItemReference newStatusItem, String inquiryNumber) {
        InquiryEntity inquiryEntity = new InquiryEntity();
        inquiryEntity.setNumber(inquiryNumber);
        inquiryEntity.setSource(InquirySource.MANUAL);
        inquiryEntity.setRequesterName(TextCleaner.required(createInquiryRequestDTO.requesterName()));
        inquiryEntity.setRequesterEmail(TextCleaner.optionalLowerCase(createInquiryRequestDTO.requesterEmail()));
        inquiryEntity.setRequesterPhone(TextCleaner.optional(createInquiryRequestDTO.requesterPhone()));
        inquiryEntity.setCompanyName(TextCleaner.optional(createInquiryRequestDTO.companyName()));
        inquiryEntity.setBusinessId(createInquiryRequestDTO.businessId());
        inquiryEntity.setQueryTypeItemId(queryTypeItem.id());
        inquiryEntity.setStatusItemId(newStatusItem.id());
        inquiryEntity.setSubject(TextCleaner.required(createInquiryRequestDTO.subject()));
        inquiryEntity.setMessage(TextCleaner.required(createInquiryRequestDTO.message()));
        return inquiryEntity;
    }

    /**
     * Copies the three editable fields onto the entity, checking a new business or query type, and returns the names
     * of the fields whose value changed.
     */
    private List<String> applyEditableFields(InquiryEntity inquiryEntity,
            UpdateInquiryRequestDTO updateInquiryRequestDTO) {
        List<String> changedFields = new ArrayList<>();
        UUID newBusinessId = updateInquiryRequestDTO.businessId();
        if (!Objects.equals(inquiryEntity.getBusinessId(), newBusinessId)) {
            if (newBusinessId != null) {
                inquiryReferenceValidator.requireLinkableBusiness(newBusinessId);
            }
            inquiryEntity.setBusinessId(newBusinessId);
            changedFields.add("businessId");
        }
        UUID newQueryTypeItemId = updateInquiryRequestDTO.queryTypeItemId();
        if (!Objects.equals(inquiryEntity.getQueryTypeItemId(), newQueryTypeItemId)) {
            inquiryEntity.setQueryTypeItemId(inquiryReferenceValidator.requireActiveQueryType(newQueryTypeItemId).id());
            changedFields.add("queryTypeItemId");
        }
        String newCompanyName = TextCleaner.optional(updateInquiryRequestDTO.companyName());
        if (!Objects.equals(inquiryEntity.getCompanyName(), newCompanyName)) {
            inquiryEntity.setCompanyName(newCompanyName);
            changedFields.add("companyName");
        }
        return changedFields;
    }

    /**
     * Writes the history line for a business that was linked, changed or removed.
     */
    private void recordBusinessLinkChange(InquiryEntity savedInquiry, UUID actorUserId) {
        boolean linked = savedInquiry.getBusinessId() != null;
        historyRecorder.record(InquiryConstants.PARENT_TYPE, savedInquiry.getId(),
                (linked ? InquiryEventType.INQUIRY_BUSINESS_LINKED : InquiryEventType.INQUIRY_BUSINESS_UNLINKED)
                        .name(),
                linked ? BUSINESS_LINKED_SUMMARY : BUSINESS_UNLINKED_SUMMARY, savedInquiry.getBusinessId(),
                actorUserId);
    }
}
