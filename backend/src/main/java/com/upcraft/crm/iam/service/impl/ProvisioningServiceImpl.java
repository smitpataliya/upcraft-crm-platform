package com.upcraft.crm.iam.service.impl;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.upcraft.crm.audit.enums.AuditAction;
import com.upcraft.crm.audit.enums.AuditEntityType;
import com.upcraft.crm.audit.service.AuditLogService;
import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.common.util.TokenHasher;
import com.upcraft.crm.common.util.UuidV7Generator;
import com.upcraft.crm.iam.config.CrmInvitationProperties;
import com.upcraft.crm.iam.entity.InvitationEntity;
import com.upcraft.crm.iam.entity.RoleEntity;
import com.upcraft.crm.iam.entity.TenantMembershipEntity;
import com.upcraft.crm.iam.enums.MembershipStatus;
import com.upcraft.crm.iam.enums.SystemRole;
import com.upcraft.crm.iam.model.BusinessProvisionedEvent;
import com.upcraft.crm.iam.model.ProvisionBusinessRequest;
import com.upcraft.crm.iam.model.ProvisionedBusiness;
import com.upcraft.crm.iam.repository.InvitationRepository;
import com.upcraft.crm.iam.repository.PlatformProvisioningRepository;
import com.upcraft.crm.iam.repository.RoleRepository;
import com.upcraft.crm.iam.repository.TenantMembershipRepository;
import com.upcraft.crm.iam.service.ProvisioningService;
import com.upcraft.crm.platform.tenancy.TenantScope;

/**
 * Creates a business and its Admin in one transaction (ADR-0011). The new business id is bound to the
 * transaction before it starts, so the tenant-scoped rows (role, membership, invitation) pass Row-Level
 * Security; the two global rows go through one database function. If any step fails, nothing is kept.
 */
@Slf4j
@Service
public class ProvisioningServiceImpl implements ProvisioningService {

    private static final Pattern NON_SLUG_CHARACTERS = Pattern.compile("[^a-z0-9]+");
    private static final Pattern EDGE_HYPHENS = Pattern.compile("^-+|-+$");
    private static final int MAX_SLUG_LENGTH = 63;

    private final PlatformProvisioningRepository platformProvisioningRepository;
    private final RoleRepository roleRepository;
    private final TenantMembershipRepository tenantMembershipRepository;
    private final InvitationRepository invitationRepository;
    private final AuditLogService auditLogService;
    private final CrmInvitationProperties crmInvitationProperties;
    private final Clock applicationClock;
    private final Validator validator;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final TransactionTemplate writeTransactionTemplate;

    /**
     * Creates the service.
     *
     * @param platformProvisioningRepository creates the business and the buyer account
     * @param roleRepository stores the ADMIN role
     * @param tenantMembershipRepository stores the buyer's membership
     * @param invitationRepository stores the invitation
     * @param auditLogService records provisioning and invitation renewal
     * @param crmInvitationProperties holds how long an invitation is valid
     * @param applicationClock the application clock
     * @param validator checks the input
     * @param applicationEventPublisher tells other modules that a business was created, inside the transaction
     * @param platformTransactionManager the tenant-aware transaction manager
     */
    public ProvisioningServiceImpl(PlatformProvisioningRepository platformProvisioningRepository,
            RoleRepository roleRepository, TenantMembershipRepository tenantMembershipRepository,
            InvitationRepository invitationRepository, AuditLogService auditLogService,
            CrmInvitationProperties crmInvitationProperties, Clock applicationClock, Validator validator,
            ApplicationEventPublisher applicationEventPublisher,
            PlatformTransactionManager platformTransactionManager) {
        this.platformProvisioningRepository = platformProvisioningRepository;
        this.roleRepository = roleRepository;
        this.tenantMembershipRepository = tenantMembershipRepository;
        this.invitationRepository = invitationRepository;
        this.auditLogService = auditLogService;
        this.crmInvitationProperties = crmInvitationProperties;
        this.applicationClock = applicationClock;
        this.validator = validator;
        this.applicationEventPublisher = applicationEventPublisher;
        this.writeTransactionTemplate = new TransactionTemplate(platformTransactionManager);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public ProvisionedBusiness provisionBusiness(ProvisionBusinessRequest provisionBusinessRequest) {
        Set<ConstraintViolation<ProvisionBusinessRequest>> violations = validator.validate(provisionBusinessRequest);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
        Instant now = applicationClock.instant();
        String businessName = provisionBusinessRequest.businessName().trim();
        String businessSlug = provisionBusinessRequest.businessSlug() != null
                ? provisionBusinessRequest.businessSlug()
                : deriveSlug(businessName);
        String buyerEmail = provisionBusinessRequest.buyerEmail().trim().toLowerCase(Locale.ROOT);
        String buyerFullName = provisionBusinessRequest.buyerFullName().trim();
        UUID tenantId = UuidV7Generator.generate(now);
        UUID userId = UuidV7Generator.generate(now);
        String invitationToken = TokenHasher.generateToken();
        Instant invitationExpiresAt = now.plus(crmInvitationProperties.validity());

        UUID membershipId;
        try (TenantScope tenantScope = TenantScope.open(tenantId)) {
            membershipId = writeTransactionTemplate.execute(transactionStatus -> createBusinessRecords(
                    tenantId, businessName, businessSlug, userId, buyerEmail, buyerFullName,
                    TokenHasher.sha256Hex(invitationToken), invitationExpiresAt));
        }
        log.info("Business provisioned. tenantId={}, userId={}, invitationExpiresAt={}",
                tenantId, userId, invitationExpiresAt);
        return new ProvisionedBusiness(tenantId, userId, membershipId, invitationToken, invitationExpiresAt);
    }

    /**
     * Writes everything for the new business inside the one transaction: the business and buyer account
     * (through the database function), then the ADMIN role, the INVITED membership and the invitation.
     * The role is written first because the membership refers to it.
     */
    private UUID createBusinessRecords(UUID tenantId, String businessName, String businessSlug, UUID userId,
            String buyerEmail, String buyerFullName, String tokenHash, Instant invitationExpiresAt) {
        String outcome = platformProvisioningRepository.createBusinessAndBuyer(
                tenantId, businessName, businessSlug, userId, buyerEmail, buyerFullName);
        if (PlatformProvisioningRepository.OUTCOME_EMAIL_TAKEN.equals(outcome)) {
            throw new ConflictException(ErrorCode.EMAIL_ALREADY_REGISTERED, "Provisioning refused: email taken");
        }
        if (PlatformProvisioningRepository.OUTCOME_SLUG_TAKEN.equals(outcome)) {
            throw new ConflictException(ErrorCode.SLUG_ALREADY_TAKEN,
                    "Provisioning refused: business address taken slug=" + businessSlug);
        }
        RoleEntity adminRoleEntity = new RoleEntity();
        adminRoleEntity.setName(SystemRole.ADMIN.getRoleName());
        adminRoleEntity.setDescription(SystemRole.ADMIN.getRoleDescription());
        adminRoleEntity.setSystemRole(true);
        roleRepository.saveAndFlush(adminRoleEntity);

        TenantMembershipEntity tenantMembershipEntity = new TenantMembershipEntity();
        tenantMembershipEntity.setUserId(userId);
        tenantMembershipEntity.setRoleId(adminRoleEntity.getId());
        tenantMembershipEntity.setMembershipStatus(MembershipStatus.INVITED);
        tenantMembershipRepository.saveAndFlush(tenantMembershipEntity);

        saveInvitation(tenantMembershipEntity.getId(), userId, tokenHash, invitationExpiresAt);
        auditLogService.record(tenantId, null, AuditAction.BUSINESS_PROVISIONED, AuditEntityType.TENANT, tenantId,
                Map.of("slug", businessSlug, "adminUserId", userId.toString()));
        // Synchronous: listeners (for example the master lists) run in this transaction; a failure rolls it back.
        applicationEventPublisher.publishEvent(new BusinessProvisionedEvent(tenantId));
        return tenantMembershipEntity.getId();
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public ProvisionedBusiness reinviteBuyer(String businessSlug) {
        String normalizedSlug = businessSlug.trim().toLowerCase(Locale.ROOT);
        UUID tenantId = platformProvisioningRepository.findBusinessIdBySlug(normalizedSlug).orElseThrow(
                () -> new ConflictException(ErrorCode.NO_PENDING_INVITATION,
                        "Re-invite refused: no business with slug=" + normalizedSlug));
        Instant now = applicationClock.instant();
        String invitationToken = TokenHasher.generateToken();
        Instant invitationExpiresAt = now.plus(crmInvitationProperties.validity());

        ProvisionedBusiness provisionedBusiness;
        try (TenantScope tenantScope = TenantScope.open(tenantId)) {
            provisionedBusiness = writeTransactionTemplate.execute(transactionStatus -> replaceInvitation(
                    tenantId, now, invitationToken, invitationExpiresAt));
        }
        log.info("Invitation renewed. tenantId={}, userId={}, invitationExpiresAt={}",
                tenantId, provisionedBusiness.userId(), invitationExpiresAt);
        return provisionedBusiness;
    }

    /**
     * Inside one transaction bound to the business: finds the one Admin who has not accepted, revokes that
     * membership's open invitations and issues a new one. Anything other than exactly one waiting Admin is a
     * refusal, so nothing is guessed.
     */
    private ProvisionedBusiness replaceInvitation(UUID tenantId, Instant now, String invitationToken,
            Instant invitationExpiresAt) {
        List<TenantMembershipEntity> waitingAdmins =
                tenantMembershipRepository.findPendingAdminMemberships(MembershipStatus.INVITED);
        if (waitingAdmins.size() != 1) {
            throw new ConflictException(ErrorCode.NO_PENDING_INVITATION,
                    "Re-invite refused: tenantId=" + tenantId + " has " + waitingAdmins.size()
                            + " Admin memberships waiting, expected exactly one");
        }
        TenantMembershipEntity waitingAdmin = waitingAdmins.get(0);
        int revokedInvitations = invitationRepository.revokeOpenInvitations(waitingAdmin.getId(), now);
        UUID newInvitationId = saveInvitation(waitingAdmin.getId(), waitingAdmin.getUserId(),
                TokenHasher.sha256Hex(invitationToken), invitationExpiresAt);
        auditLogService.record(tenantId, null, AuditAction.INVITATION_RENEWED, AuditEntityType.INVITATION,
                newInvitationId, Map.of("membershipId", waitingAdmin.getId().toString(),
                        "revokedInvitations", revokedInvitations));
        return new ProvisionedBusiness(tenantId, waitingAdmin.getUserId(), waitingAdmin.getId(), invitationToken,
                invitationExpiresAt);
    }

    /**
     * Stores one new single-use invitation (only the hash of the token) for a membership and returns its id.
     */
    private UUID saveInvitation(UUID membershipId, UUID userId, String tokenHash, Instant invitationExpiresAt) {
        InvitationEntity invitationEntity = new InvitationEntity();
        invitationEntity.setMembershipId(membershipId);
        invitationEntity.setUserId(userId);
        invitationEntity.setTokenHash(tokenHash);
        invitationEntity.setExpiresAt(invitationExpiresAt);
        return invitationRepository.saveAndFlush(invitationEntity).getId();
    }

    /**
     * Makes a business address from the name: lower case, runs of other characters become one hyphen,
     * at most 63 characters. A name with no letters or digits cannot give an address, so the caller must
     * pass one.
     */
    private String deriveSlug(String businessName) {
        String hyphenated = NON_SLUG_CHARACTERS.matcher(businessName.toLowerCase(Locale.ROOT)).replaceAll("-");
        String trimmed = EDGE_HYPHENS.matcher(hyphenated).replaceAll("");
        String shortened = trimmed.length() > MAX_SLUG_LENGTH ? trimmed.substring(0, MAX_SLUG_LENGTH) : trimmed;
        String derivedSlug = EDGE_HYPHENS.matcher(shortened).replaceAll("");
        if (derivedSlug.isEmpty()) {
            throw new IllegalArgumentException(
                    "The business name has no letters or digits, so a business address must be given");
        }
        return derivedSlug;
    }
}
