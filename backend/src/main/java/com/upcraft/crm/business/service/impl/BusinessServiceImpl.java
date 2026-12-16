package com.upcraft.crm.business.service.impl;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.upcraft.crm.audit.enums.AuditAction;
import com.upcraft.crm.audit.enums.AuditEntityType;
import com.upcraft.crm.audit.service.AuditLogService;
import com.upcraft.crm.business.config.CrmBusinessProperties;
import com.upcraft.crm.business.dto.request.CreateBusinessRequestDTO;
import com.upcraft.crm.business.dto.request.UpdateBusinessRequestDTO;
import com.upcraft.crm.business.dto.response.BusinessResponseDTO;
import com.upcraft.crm.business.dto.response.BusinessSummaryResponseDTO;
import com.upcraft.crm.business.entity.BusinessEntity;
import com.upcraft.crm.business.mapper.BusinessMapper;
import com.upcraft.crm.business.repository.BusinessRepository;
import com.upcraft.crm.business.service.BusinessDependents;
import com.upcraft.crm.business.service.BusinessService;
import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.enums.RecordStatus;
import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.common.exception.NotFoundException;
import com.upcraft.crm.common.persistence.TenantAdvisoryLockRepository;
import com.upcraft.crm.common.util.ListQuerySupport;
import com.upcraft.crm.common.util.TextCleaner;

/**
 * Business management. Every write runs in one transaction bound to the workspace (the request filter bound it),
 * is checked against the version the editor loaded, and writes its audit entry in the same transaction. The audit
 * entry names the fields that changed, never their values.
 */
@Service
public class BusinessServiceImpl implements BusinessService {

    private static final String BUSINESS_LIMIT_LOCK = "crm.business.limit";
    private static final String SORT_NAME = "name";
    private static final String SORT_CITY = "city";
    private static final String SORT_CREATED_AT = "createdAt";
    private static final Map<String, String> SORTABLE_PROPERTIES = Map.of(
            SORT_NAME, "name", SORT_CITY, "city", SORT_CREATED_AT, "createdAt");

    private final BusinessRepository businessRepository;
    private final BusinessDependents businessDependents;
    private final BusinessMapper businessMapper;
    private final AuditLogService auditLogService;
    private final CrmBusinessProperties crmBusinessProperties;
    private final TenantAdvisoryLockRepository tenantAdvisoryLockRepository;
    private final Clock applicationClock;
    private final TransactionTemplate readOnlyTransactionTemplate;
    private final TransactionTemplate writeTransactionTemplate;

    /**
     * Creates the service.
     *
     * @param businessRepository reads and writes businesses
     * @param businessDependents counts what depends on a business
     * @param businessMapper converts rows to response DTOs
     * @param auditLogService records every change
     * @param crmBusinessProperties holds the most businesses one workspace may have
     * @param tenantAdvisoryLockRepository makes creates of one workspace take turns at the limit check
     * @param applicationClock the application clock
     * @param platformTransactionManager the tenant-aware transaction manager
     */
    public BusinessServiceImpl(BusinessRepository businessRepository, BusinessDependents businessDependents,
            BusinessMapper businessMapper, AuditLogService auditLogService,
            CrmBusinessProperties crmBusinessProperties, TenantAdvisoryLockRepository tenantAdvisoryLockRepository,
            Clock applicationClock, PlatformTransactionManager platformTransactionManager) {
        this.businessRepository = businessRepository;
        this.businessDependents = businessDependents;
        this.businessMapper = businessMapper;
        this.auditLogService = auditLogService;
        this.crmBusinessProperties = crmBusinessProperties;
        this.tenantAdvisoryLockRepository = tenantAdvisoryLockRepository;
        this.applicationClock = applicationClock;
        this.readOnlyTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.readOnlyTransactionTemplate.setReadOnly(true);
        this.writeTransactionTemplate = new TransactionTemplate(platformTransactionManager);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public PageResponseDTO<BusinessResponseDTO> listBusinesses(String searchText, Boolean active, int page, int size,
            String sortBy, String sortDirection) {
        Pageable pageable = ListQuerySupport.buildPageable(page, size, sortBy, sortDirection, SORTABLE_PROPERTIES,
                SORT_CREATED_AT, Sort.Direction.DESC);
        Specification<BusinessEntity> filter = buildFilter(ListQuerySupport.toContainsPattern(searchText), active);
        return readOnlyTransactionTemplate.execute(transactionStatus -> {
            Page<BusinessEntity> foundPage = businessRepository.findAll(filter, pageable);
            return PageResponseDTO.of(foundPage, foundPage.getContent().stream().map(businessMapper::toResponse)
                    .toList());
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public BusinessResponseDTO getBusiness(UUID businessId) {
        return readOnlyTransactionTemplate.execute(
                transactionStatus -> businessMapper.toResponse(loadBusiness(businessId)));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public BusinessSummaryResponseDTO getSummary(UUID businessId) {
        return readOnlyTransactionTemplate.execute(transactionStatus -> {
            loadBusiness(businessId);
            return new BusinessSummaryResponseDTO(businessDependents.countContacts(businessId));
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public BusinessResponseDTO createBusiness(CreateBusinessRequestDTO createBusinessRequestDTO, UUID actorUserId,
            UUID tenantId) {
        return executeWrite(() -> {
            // One create at a time per workspace, so two parallel creates cannot both pass the limit check.
            tenantAdvisoryLockRepository.acquireUntilTransactionEnds(BUSINESS_LIMIT_LOCK, tenantId);
            if (businessRepository.count() >= crmBusinessProperties.maxBusinessesPerTenant()) {
                throw new ConflictException(ErrorCode.BUSINESS_LIMIT_REACHED, "Business limit reached");
            }
            BusinessEntity businessEntity = new BusinessEntity();
            applyFields(businessEntity, createBusinessRequestDTO.name(), createBusinessRequestDTO.website(),
                    createBusinessRequestDTO.email(), createBusinessRequestDTO.phonePrimary(),
                    createBusinessRequestDTO.phoneSecondary(), createBusinessRequestDTO.addressLine(),
                    createBusinessRequestDTO.city(), createBusinessRequestDTO.state(),
                    createBusinessRequestDTO.country(), createBusinessRequestDTO.industry(),
                    createBusinessRequestDTO.services(), createBusinessRequestDTO.code(),
                    createBusinessRequestDTO.externalRef());
            BusinessEntity savedBusiness = businessRepository.saveAndFlush(businessEntity);
            auditLogService.record(tenantId, actorUserId, AuditAction.CRM_BUSINESS_CREATED,
                    AuditEntityType.CRM_BUSINESS, savedBusiness.getId(), Map.of());
            return businessMapper.toResponse(savedBusiness);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public BusinessResponseDTO updateBusiness(UUID businessId, UpdateBusinessRequestDTO updateBusinessRequestDTO,
            UUID actorUserId, UUID tenantId) {
        return executeWrite(() -> {
            BusinessEntity businessEntity = loadBusiness(businessId);
            assertCurrentVersion(businessEntity, updateBusinessRequestDTO.version());
            List<String> changedFields = applyFields(businessEntity, updateBusinessRequestDTO.name(),
                    updateBusinessRequestDTO.website(), updateBusinessRequestDTO.email(),
                    updateBusinessRequestDTO.phonePrimary(), updateBusinessRequestDTO.phoneSecondary(),
                    updateBusinessRequestDTO.addressLine(), updateBusinessRequestDTO.city(),
                    updateBusinessRequestDTO.state(), updateBusinessRequestDTO.country(),
                    updateBusinessRequestDTO.industry(), updateBusinessRequestDTO.services(),
                    updateBusinessRequestDTO.code(), updateBusinessRequestDTO.externalRef());
            if (changedFields.isEmpty()) {
                return businessMapper.toResponse(businessEntity);
            }
            BusinessEntity savedBusiness = businessRepository.saveAndFlush(businessEntity);
            auditLogService.record(tenantId, actorUserId, AuditAction.CRM_BUSINESS_UPDATED,
                    AuditEntityType.CRM_BUSINESS, businessId, Map.of("fields", changedFields));
            return businessMapper.toResponse(savedBusiness);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public BusinessResponseDTO setActive(UUID businessId, boolean active, UUID actorUserId, UUID tenantId) {
        return executeWrite(() -> {
            BusinessEntity businessEntity = loadBusiness(businessId);
            if (businessEntity.isActive() == active) {
                return businessMapper.toResponse(businessEntity);
            }
            businessEntity.setActive(active);
            BusinessEntity savedBusiness = businessRepository.saveAndFlush(businessEntity);
            auditLogService.record(tenantId, actorUserId,
                    active ? AuditAction.CRM_BUSINESS_ACTIVATED : AuditAction.CRM_BUSINESS_DEACTIVATED,
                    AuditEntityType.CRM_BUSINESS, businessId, Map.of());
            return businessMapper.toResponse(savedBusiness);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void deleteBusiness(UUID businessId, UUID actorUserId, UUID tenantId) {
        executeWrite(() -> {
            // An exclusive row lock until commit: a contact cannot be added to this business while its contacts are
            // counted and the business is marked deleted.
            BusinessEntity businessEntity = businessRepository.findByIdExclusiveLock(businessId).orElseThrow(
                    () -> new NotFoundException(ErrorCode.RESOURCE_NOT_FOUND,
                            "No such business. businessId=" + businessId));
            if (businessDependents.countContacts(businessId) > 0) {
                throw new ConflictException(ErrorCode.BUSINESS_HAS_CONTACTS,
                        "Business still has contacts. businessId=" + businessId);
            }
            businessEntity.setStatus(RecordStatus.DELETED);
            businessEntity.setDeletedAt(applicationClock.instant());
            businessEntity.setDeletedBy(actorUserId.toString());
            businessRepository.saveAndFlush(businessEntity);
            auditLogService.record(tenantId, actorUserId, AuditAction.CRM_BUSINESS_DELETED,
                    AuditEntityType.CRM_BUSINESS, businessId, Map.of());
            return null;
        });
    }

    /**
     * Runs a change in one write transaction and turns a lost optimistic-lock race into the 409 the editor
     * expects.
     */
    private <ResultType> ResultType executeWrite(Supplier<ResultType> businessChange) {
        try {
            return writeTransactionTemplate.execute(transactionStatus -> businessChange.get());
        } catch (ObjectOptimisticLockingFailureException lostRace) {
            throw new ConflictException(ErrorCode.BUSINESS_VERSION_CONFLICT, "Business changed concurrently");
        }
    }

    /**
     * Finds a business of the current workspace; one of another workspace is "not found" too.
     */
    private BusinessEntity loadBusiness(UUID businessId) {
        return businessRepository.findById(businessId).orElseThrow(() -> new NotFoundException(
                ErrorCode.RESOURCE_NOT_FOUND, "No such business. businessId=" + businessId));
    }

    /**
     * Refuses the change when the editor loaded an older version than the stored one.
     */
    private void assertCurrentVersion(BusinessEntity businessEntity, Long requestedVersion) {
        if (requestedVersion == null || businessEntity.getVersion() != requestedVersion) {
            throw new ConflictException(ErrorCode.BUSINESS_VERSION_CONFLICT,
                    "Outdated business version. businessId=" + businessEntity.getId());
        }
    }

    /**
     * Copies the cleaned fields onto the entity and returns the names of the fields whose value changed (all
     * fields that are set, for a new business).
     */
    private List<String> applyFields(BusinessEntity businessEntity, String name, String website, String email,
            String phonePrimary, String phoneSecondary, String addressLine, String city, String state,
            String country, String industry, String services, String code, String externalRef) {
        List<String> changedFields = new ArrayList<>();
        Map<String, String[]> fieldChanges = new LinkedHashMap<>();
        fieldChanges.put("name", new String[] {businessEntity.getName(), TextCleaner.required(name)});
        fieldChanges.put("website", new String[] {businessEntity.getWebsite(), TextCleaner.optional(website)});
        fieldChanges.put("email", new String[] {businessEntity.getEmail(), TextCleaner.optionalLowerCase(email)});
        fieldChanges.put("phonePrimary",
                new String[] {businessEntity.getPhonePrimary(), TextCleaner.optional(phonePrimary)});
        fieldChanges.put("phoneSecondary",
                new String[] {businessEntity.getPhoneSecondary(), TextCleaner.optional(phoneSecondary)});
        fieldChanges.put("addressLine",
                new String[] {businessEntity.getAddressLine(), TextCleaner.optional(addressLine)});
        fieldChanges.put("city", new String[] {businessEntity.getCity(), TextCleaner.optional(city)});
        fieldChanges.put("state", new String[] {businessEntity.getState(), TextCleaner.optional(state)});
        fieldChanges.put("country", new String[] {businessEntity.getCountry(), TextCleaner.optional(country)});
        fieldChanges.put("industry", new String[] {businessEntity.getIndustry(), TextCleaner.optional(industry)});
        fieldChanges.put("services", new String[] {businessEntity.getServices(), TextCleaner.optional(services)});
        fieldChanges.put("code", new String[] {businessEntity.getCode(), TextCleaner.optional(code)});
        fieldChanges.put("externalRef",
                new String[] {businessEntity.getExternalRef(), TextCleaner.optional(externalRef)});
        fieldChanges.forEach((fieldName, beforeAndAfter) -> {
            if (!Objects.equals(beforeAndAfter[0], beforeAndAfter[1])) {
                changedFields.add(fieldName);
            }
        });
        businessEntity.setName(fieldChanges.get("name")[1]);
        businessEntity.setWebsite(fieldChanges.get("website")[1]);
        businessEntity.setEmail(fieldChanges.get("email")[1]);
        businessEntity.setPhonePrimary(fieldChanges.get("phonePrimary")[1]);
        businessEntity.setPhoneSecondary(fieldChanges.get("phoneSecondary")[1]);
        businessEntity.setAddressLine(fieldChanges.get("addressLine")[1]);
        businessEntity.setCity(fieldChanges.get("city")[1]);
        businessEntity.setState(fieldChanges.get("state")[1]);
        businessEntity.setCountry(fieldChanges.get("country")[1]);
        businessEntity.setIndustry(fieldChanges.get("industry")[1]);
        businessEntity.setServices(fieldChanges.get("services")[1]);
        businessEntity.setCode(fieldChanges.get("code")[1]);
        businessEntity.setExternalRef(fieldChanges.get("externalRef")[1]);
        return changedFields;
    }

    /**
     * Builds the list filter: the state, and the search text matched (case-insensitive, contains) against name,
     * city, email and code.
     */
    private Specification<BusinessEntity> buildFilter(String containsPattern, Boolean active) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (active != null) {
                predicates.add(criteriaBuilder.equal(root.get("active"), active));
            }
            if (containsPattern != null) {
                List<Predicate> anyField = new ArrayList<>();
                for (String propertyName : List.of("name", "city", "email", "code")) {
                    Expression<String> lowered = criteriaBuilder.lower(root.get(propertyName));
                    anyField.add(criteriaBuilder.like(lowered, containsPattern, ListQuerySupport.likeEscapeCharacter()));
                }
                predicates.add(criteriaBuilder.or(anyField.toArray(Predicate[]::new)));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }
}
