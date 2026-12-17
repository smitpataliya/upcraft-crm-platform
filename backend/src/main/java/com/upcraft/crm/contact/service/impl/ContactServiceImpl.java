package com.upcraft.crm.contact.service.impl;

import java.time.Clock;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import jakarta.persistence.criteria.Predicate;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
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
import com.upcraft.crm.business.service.BusinessReferenceService;
import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.enums.RecordStatus;
import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.common.exception.NotFoundException;
import com.upcraft.crm.common.persistence.TenantAdvisoryLockRepository;
import com.upcraft.crm.common.util.ListQuerySupport;
import com.upcraft.crm.common.util.TextCleaner;
import com.upcraft.crm.contact.config.CrmContactProperties;
import com.upcraft.crm.contact.dto.request.CreateContactRequestDTO;
import com.upcraft.crm.contact.dto.request.UpdateContactRequestDTO;
import com.upcraft.crm.contact.dto.response.ContactResponseDTO;
import com.upcraft.crm.contact.entity.ContactEntity;
import com.upcraft.crm.contact.enums.ContactTrait;
import com.upcraft.crm.contact.mapper.ContactMapper;
import com.upcraft.crm.contact.repository.ContactRepository;
import com.upcraft.crm.contact.service.ContactService;

/**
 * Contact management. Every write runs in one transaction bound to the workspace (the request filter bound it), is
 * checked against the version the editor loaded, and writes its audit entry in the same transaction. A contact holds
 * personal data, so the audit entry and every log line carry ids and field names only, never values.
 */
@Service
public class ContactServiceImpl implements ContactService {

    private static final String CONTACT_LIMIT_LOCK = "crm.contact.limit";
    private static final String SORT_FULL_NAME = "fullName";
    private static final String SORT_TITLE = "title";
    private static final String SORT_CREATED_AT = "createdAt";
    private static final Map<String, String> SORTABLE_PROPERTIES = Map.of(
            SORT_FULL_NAME, "fullName", SORT_TITLE, "title", SORT_CREATED_AT, "createdAt");
    private static final int MAX_CONTACTS_PER_BUSINESS_LIST = 200;

    private final ContactRepository contactRepository;
    private final BusinessReferenceService businessReferenceService;
    private final ContactMapper contactMapper;
    private final AuditLogService auditLogService;
    private final CrmContactProperties crmContactProperties;
    private final TenantAdvisoryLockRepository tenantAdvisoryLockRepository;
    private final Clock applicationClock;
    private final TransactionTemplate readOnlyTransactionTemplate;
    private final TransactionTemplate writeTransactionTemplate;

    /**
     * Creates the service.
     *
     * @param contactRepository reads and writes contacts
     * @param businessReferenceService finds the business of a contact
     * @param contactMapper converts rows to response DTOs
     * @param auditLogService records every change
     * @param crmContactProperties holds the most contacts one workspace may have
     * @param tenantAdvisoryLockRepository makes creates of one workspace take turns at the limit check
     * @param applicationClock the application clock
     * @param platformTransactionManager the tenant-aware transaction manager
     */
    public ContactServiceImpl(ContactRepository contactRepository,
            BusinessReferenceService businessReferenceService, ContactMapper contactMapper,
            AuditLogService auditLogService, CrmContactProperties crmContactProperties,
            TenantAdvisoryLockRepository tenantAdvisoryLockRepository, Clock applicationClock,
            PlatformTransactionManager platformTransactionManager) {
        this.contactRepository = contactRepository;
        this.businessReferenceService = businessReferenceService;
        this.contactMapper = contactMapper;
        this.auditLogService = auditLogService;
        this.crmContactProperties = crmContactProperties;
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
    public PageResponseDTO<ContactResponseDTO> listContacts(String searchText, UUID businessId, Boolean active,
            Boolean emailUnsubscribed, int page, int size, String sortBy, String sortDirection) {
        Pageable pageable = ListQuerySupport.buildPageable(page, size, sortBy, sortDirection, SORTABLE_PROPERTIES,
                SORT_CREATED_AT, Sort.Direction.DESC);
        Specification<ContactEntity> filter = buildFilter(ListQuerySupport.toContainsPattern(searchText), businessId,
                active, emailUnsubscribed);
        return readOnlyTransactionTemplate.execute(transactionStatus -> {
            Page<ContactEntity> foundPage = contactRepository.findAll(filter, pageable);
            return PageResponseDTO.of(foundPage, toResponses(foundPage.getContent()));
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<ContactResponseDTO> listContactsOfBusiness(UUID businessId) {
        Specification<ContactEntity> filter = buildFilter(null, businessId, null, null);
        Pageable pageable = PageRequest.of(0, MAX_CONTACTS_PER_BUSINESS_LIST,
                Sort.by(Sort.Direction.ASC, "fullName").and(Sort.by(Sort.Direction.ASC, "id")));
        return readOnlyTransactionTemplate.execute(transactionStatus -> {
            if (!businessReferenceService.exists(businessId)) {
                throw new NotFoundException(ErrorCode.RESOURCE_NOT_FOUND, "No such business. businessId=" + businessId);
            }
            return toResponses(contactRepository.findAll(filter, pageable).getContent());
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public ContactResponseDTO getContact(UUID contactId) {
        return readOnlyTransactionTemplate.execute(
                transactionStatus -> toResponses(List.of(loadContact(contactId))).get(0));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public ContactResponseDTO createContact(CreateContactRequestDTO createContactRequestDTO, UUID actorUserId,
            UUID tenantId) {
        return executeWrite(() -> {
            BusinessReferenceService.BusinessReference business =
                    businessReferenceService.requireActiveBusiness(createContactRequestDTO.businessId());
            // One create at a time per workspace, so two parallel creates cannot both pass the limit check.
            tenantAdvisoryLockRepository.acquireUntilTransactionEnds(CONTACT_LIMIT_LOCK, tenantId);
            if (contactRepository.count() >= crmContactProperties.maxContactsPerTenant()) {
                throw new ConflictException(ErrorCode.CONTACT_LIMIT_REACHED, "Contact limit reached");
            }
            ContactEntity contactEntity = new ContactEntity();
            contactEntity.setBusinessId(business.id());
            applyFields(contactEntity, createContactRequestDTO.fullName(), createContactRequestDTO.title(),
                    createContactRequestDTO.email(), createContactRequestDTO.phone(),
                    createContactRequestDTO.linkedinUrl(), createContactRequestDTO.responsibility(),
                    createContactRequestDTO.remarks(), createContactRequestDTO.workingHoursStart(),
                    createContactRequestDTO.workingHoursEnd(),
                    createContactRequestDTO.active() == null || createContactRequestDTO.active(),
                    createContactRequestDTO.emailUnsubscribed() != null && createContactRequestDTO.emailUnsubscribed(),
                    createContactRequestDTO.traits());
            ContactEntity savedContact = contactRepository.saveAndFlush(contactEntity);
            auditLogService.record(tenantId, actorUserId, AuditAction.CONTACT_CREATED, AuditEntityType.CONTACT,
                    savedContact.getId(), Map.of("businessId", business.id().toString()));
            return contactMapper.toResponse(savedContact, business.name());
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public ContactResponseDTO updateContact(UUID contactId, UpdateContactRequestDTO updateContactRequestDTO,
            UUID actorUserId, UUID tenantId) {
        return executeWrite(() -> {
            ContactEntity contactEntity = loadContact(contactId);
            assertCurrentVersion(contactEntity, updateContactRequestDTO.version());
            List<String> changedFields = applyFields(contactEntity, updateContactRequestDTO.fullName(),
                    updateContactRequestDTO.title(), updateContactRequestDTO.email(),
                    updateContactRequestDTO.phone(), updateContactRequestDTO.linkedinUrl(),
                    updateContactRequestDTO.responsibility(), updateContactRequestDTO.remarks(),
                    updateContactRequestDTO.workingHoursStart(), updateContactRequestDTO.workingHoursEnd(),
                    updateContactRequestDTO.active(), updateContactRequestDTO.emailUnsubscribed(),
                    updateContactRequestDTO.traits());
            if (changedFields.isEmpty()) {
                return toResponses(List.of(contactEntity)).get(0);
            }
            ContactEntity savedContact = contactRepository.saveAndFlush(contactEntity);
            auditLogService.record(tenantId, actorUserId, AuditAction.CONTACT_UPDATED, AuditEntityType.CONTACT,
                    contactId, Map.of("fields", changedFields));
            return toResponses(List.of(savedContact)).get(0);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void deleteContact(UUID contactId, UUID actorUserId, UUID tenantId) {
        executeWrite(() -> {
            ContactEntity contactEntity = loadContact(contactId);
            contactEntity.setStatus(RecordStatus.DELETED);
            contactEntity.setDeletedAt(applicationClock.instant());
            contactEntity.setDeletedBy(actorUserId.toString());
            contactRepository.saveAndFlush(contactEntity);
            auditLogService.record(tenantId, actorUserId, AuditAction.CONTACT_DELETED, AuditEntityType.CONTACT,
                    contactId, Map.of("businessId", contactEntity.getBusinessId().toString()));
            return null;
        });
    }

    /**
     * Runs a change in one write transaction and turns a lost optimistic-lock race into the 409 the editor
     * expects.
     */
    private <ResultType> ResultType executeWrite(Supplier<ResultType> contactChange) {
        try {
            return writeTransactionTemplate.execute(transactionStatus -> contactChange.get());
        } catch (ObjectOptimisticLockingFailureException lostRace) {
            throw new ConflictException(ErrorCode.CONTACT_VERSION_CONFLICT, "Contact changed concurrently");
        }
    }

    /**
     * Finds a contact of the current workspace; one of another workspace is "not found" too.
     */
    private ContactEntity loadContact(UUID contactId) {
        return contactRepository.findById(contactId).orElseThrow(() -> new NotFoundException(
                ErrorCode.RESOURCE_NOT_FOUND, "No such contact. contactId=" + contactId));
    }

    /**
     * Refuses the change when the editor loaded an older version than the stored one.
     */
    private void assertCurrentVersion(ContactEntity contactEntity, Long requestedVersion) {
        if (requestedVersion == null || contactEntity.getVersion() != requestedVersion) {
            throw new ConflictException(ErrorCode.CONTACT_VERSION_CONFLICT,
                    "Outdated contact version. contactId=" + contactEntity.getId());
        }
    }

    /**
     * Converts contacts to responses, looking up the business names in one query.
     */
    private List<ContactResponseDTO> toResponses(List<ContactEntity> contactEntities) {
        Set<UUID> businessIds = contactEntities.stream().map(ContactEntity::getBusinessId)
                .collect(Collectors.toSet());
        Map<UUID, String> businessNames = businessReferenceService.findNames(businessIds);
        return contactEntities.stream()
                .map(contactEntity -> contactMapper.toResponse(contactEntity,
                        businessNames.getOrDefault(contactEntity.getBusinessId(), "")))
                .toList();
    }

    /**
     * Copies the cleaned fields onto the entity and returns the names of the fields whose value changed.
     */
    private List<String> applyFields(ContactEntity contactEntity, String fullName, String title, String email,
            String phone, String linkedinUrl, String responsibility, String remarks, LocalTime workingHoursStart,
            LocalTime workingHoursEnd, boolean active, boolean emailUnsubscribed, List<ContactTrait> traits) {
        String cleanedFullName = TextCleaner.required(fullName);
        String cleanedTitle = TextCleaner.required(title);
        String cleanedEmail = TextCleaner.optionalLowerCase(email);
        String cleanedPhone = TextCleaner.optional(phone);
        String cleanedLinkedinUrl = TextCleaner.optional(linkedinUrl);
        String cleanedResponsibility = TextCleaner.required(responsibility);
        String cleanedRemarks = TextCleaner.optional(remarks);
        List<String> cleanedTraits = cleanTraits(traits);

        Map<String, Boolean> unchangedByField = new LinkedHashMap<>();
        unchangedByField.put("fullName", Objects.equals(contactEntity.getFullName(), cleanedFullName));
        unchangedByField.put("title", Objects.equals(contactEntity.getTitle(), cleanedTitle));
        unchangedByField.put("email", Objects.equals(contactEntity.getEmail(), cleanedEmail));
        unchangedByField.put("phone", Objects.equals(contactEntity.getPhone(), cleanedPhone));
        unchangedByField.put("linkedinUrl", Objects.equals(contactEntity.getLinkedinUrl(), cleanedLinkedinUrl));
        unchangedByField.put("responsibility",
                Objects.equals(contactEntity.getResponsibility(), cleanedResponsibility));
        unchangedByField.put("remarks", Objects.equals(contactEntity.getRemarks(), cleanedRemarks));
        unchangedByField.put("workingHoursStart",
                Objects.equals(contactEntity.getWorkingHoursStart(), workingHoursStart));
        unchangedByField.put("workingHoursEnd", Objects.equals(contactEntity.getWorkingHoursEnd(), workingHoursEnd));
        unchangedByField.put("active", contactEntity.isActive() == active);
        unchangedByField.put("emailUnsubscribed", contactEntity.isEmailUnsubscribed() == emailUnsubscribed);
        unchangedByField.put("traits", Objects.equals(contactEntity.getTraits(), cleanedTraits));
        List<String> changedFields = new ArrayList<>();
        unchangedByField.forEach((fieldName, unchanged) -> {
            if (!unchanged) {
                changedFields.add(fieldName);
            }
        });

        contactEntity.setFullName(cleanedFullName);
        contactEntity.setTitle(cleanedTitle);
        contactEntity.setEmail(cleanedEmail);
        contactEntity.setPhone(cleanedPhone);
        contactEntity.setLinkedinUrl(cleanedLinkedinUrl);
        contactEntity.setResponsibility(cleanedResponsibility);
        contactEntity.setRemarks(cleanedRemarks);
        contactEntity.setWorkingHoursStart(workingHoursStart);
        contactEntity.setWorkingHoursEnd(workingHoursEnd);
        contactEntity.setActive(active);
        contactEntity.setEmailUnsubscribed(emailUnsubscribed);
        contactEntity.setTraits(cleanedTraits);
        return changedFields;
    }

    /**
     * Stores each trait once, in the order of the fixed list, so the same set always looks the same.
     */
    private List<String> cleanTraits(List<ContactTrait> traits) {
        if (traits == null) {
            return new ArrayList<>();
        }
        Set<ContactTrait> requested = Set.copyOf(traits.stream().filter(Objects::nonNull).toList());
        List<String> ordered = new ArrayList<>();
        for (ContactTrait contactTrait : ContactTrait.values()) {
            if (requested.contains(contactTrait)) {
                ordered.add(contactTrait.name());
            }
        }
        return ordered;
    }

    /**
     * Builds the list filter: the business, the two flags, and the search text matched (case-insensitive,
     * contains) against name, email and phone.
     */
    private Specification<ContactEntity> buildFilter(String containsPattern, UUID businessId, Boolean active,
            Boolean emailUnsubscribed) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (businessId != null) {
                predicates.add(criteriaBuilder.equal(root.get("businessId"), businessId));
            }
            if (active != null) {
                predicates.add(criteriaBuilder.equal(root.get("active"), active));
            }
            if (emailUnsubscribed != null) {
                predicates.add(criteriaBuilder.equal(root.get("emailUnsubscribed"), emailUnsubscribed));
            }
            if (containsPattern != null) {
                List<Predicate> anyField = new ArrayList<>();
                for (String propertyName : List.of("fullName", "email", "phone")) {
                    anyField.add(criteriaBuilder.like(criteriaBuilder.lower(root.get(propertyName)), containsPattern,
                            ListQuerySupport.likeEscapeCharacter()));
                }
                predicates.add(criteriaBuilder.or(anyField.toArray(Predicate[]::new)));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }
}
