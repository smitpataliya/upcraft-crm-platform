package com.upcraft.crm.iam.service.impl;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.upcraft.crm.audit.enums.AuditAction;
import com.upcraft.crm.audit.enums.AuditEntityType;
import com.upcraft.crm.audit.service.AuditLogService;
import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.BadRequestException;
import com.upcraft.crm.common.util.TokenHasher;
import com.upcraft.crm.iam.dto.request.AcceptInvitationRequestDTO;
import com.upcraft.crm.iam.dto.request.AcceptSignedInInvitationRequestDTO;
import com.upcraft.crm.iam.enums.AccountStatus;
import com.upcraft.crm.iam.enums.MembershipStatus;
import com.upcraft.crm.iam.repository.AppUserRepository;
import com.upcraft.crm.iam.repository.InvitationRepository;
import com.upcraft.crm.iam.repository.TenantMembershipRepository;
import com.upcraft.crm.iam.repository.UsableInvitationProjection;
import com.upcraft.crm.iam.security.LoginAttemptLimiter;
import com.upcraft.crm.iam.security.PasswordHashGate;
import com.upcraft.crm.iam.service.InvitationService;
import com.upcraft.crm.platform.tenancy.TenantScope;

/**
 * Accepts invitations (docs/plans/15-12-2026 - upcraft-crm-platform_iam-provisioning_plan.md). The token
 * is looked up by its hash through a database function; the password is hashed outside any transaction
 * and through the same bounded gate as login; then one short transaction, bound to the invitation's
 * business, uses the invitation and activates the account and the membership. Every unusable token gets
 * the same answer, and each one counts against the caller's address.
 */
@Slf4j
@Service
public class InvitationServiceImpl implements InvitationService {

    private static final String THROTTLE_KEY_FOR_INVITATIONS = "invitation-token";

    private final InvitationRepository invitationRepository;
    private final AppUserRepository appUserRepository;
    private final TenantMembershipRepository tenantMembershipRepository;
    private final AuditLogService auditLogService;
    private final PasswordEncoder passwordEncoder;
    private final PasswordHashGate passwordHashGate;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final Clock applicationClock;
    private final TransactionTemplate readOnlyTransactionTemplate;
    private final TransactionTemplate writeTransactionTemplate;

    /**
     * Creates the service.
     *
     * @param invitationRepository finds and uses invitations
     * @param appUserRepository activates the invited account
     * @param tenantMembershipRepository activates the invited membership
     * @param auditLogService records the acceptance
     * @param passwordEncoder hashes the new password (Argon2id)
     * @param passwordHashGate bounds how many hashes run at once
     * @param loginAttemptLimiter slows down token guessing per client address
     * @param applicationClock the application clock
     * @param platformTransactionManager the tenant-aware transaction manager
     */
    public InvitationServiceImpl(InvitationRepository invitationRepository, AppUserRepository appUserRepository,
            TenantMembershipRepository tenantMembershipRepository, AuditLogService auditLogService,
            PasswordEncoder passwordEncoder, PasswordHashGate passwordHashGate,
            LoginAttemptLimiter loginAttemptLimiter, Clock applicationClock,
            PlatformTransactionManager platformTransactionManager) {
        this.invitationRepository = invitationRepository;
        this.appUserRepository = appUserRepository;
        this.tenantMembershipRepository = tenantMembershipRepository;
        this.auditLogService = auditLogService;
        this.passwordEncoder = passwordEncoder;
        this.passwordHashGate = passwordHashGate;
        this.loginAttemptLimiter = loginAttemptLimiter;
        this.applicationClock = applicationClock;
        this.readOnlyTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.readOnlyTransactionTemplate.setReadOnly(true);
        this.writeTransactionTemplate = new TransactionTemplate(platformTransactionManager);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void acceptInvitation(AcceptInvitationRequestDTO acceptInvitationRequestDTO, String clientAddress) {
        Instant now = applicationClock.instant();
        loginAttemptLimiter.assertAddressAllowed(clientAddress, now);
        String tokenHash = TokenHasher.sha256Hex(acceptInvitationRequestDTO.token());
        Optional<UsableInvitationProjection> foundInvitation = readOnlyTransactionTemplate.execute(
                transactionStatus -> invitationRepository.findUsableByTokenHash(tokenHash));
        UsableInvitationProjection usableInvitation = foundInvitation.orElseThrow(
                () -> refuse(clientAddress, now, "Unknown, used, revoked or expired invitation token"));

        assertPasswordIsNotTheEmail(acceptInvitationRequestDTO.password(), usableInvitation);
        String newPasswordHash = passwordHashGate.callBounded(
                () -> passwordEncoder.encode(acceptInvitationRequestDTO.password()));
        try (TenantScope tenantScope = TenantScope.open(usableInvitation.getTenantId())) {
            writeTransactionTemplate.executeWithoutResult(transactionStatus ->
                    activateAccount(usableInvitation, newPasswordHash, clientAddress, now));
        }
        log.info("Invitation accepted. userId={}, tenantId={}", usableInvitation.getUserId(),
                usableInvitation.getTenantId());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void acceptInvitationAsSignedInUser(AcceptSignedInInvitationRequestDTO acceptSignedInInvitationRequestDTO,
            UUID signedInUserId, String clientAddress) {
        Instant now = applicationClock.instant();
        loginAttemptLimiter.assertAddressAllowed(clientAddress, now);
        String tokenHash = TokenHasher.sha256Hex(acceptSignedInInvitationRequestDTO.token());
        Optional<UsableInvitationProjection> foundInvitation = readOnlyTransactionTemplate.execute(
                transactionStatus -> invitationRepository.findUsableByTokenHash(tokenHash));
        UsableInvitationProjection usableInvitation = foundInvitation.orElseThrow(
                () -> refuse(clientAddress, now, "Unknown, used, revoked or expired invitation token"));
        if (!usableInvitation.getUserId().equals(signedInUserId)) {
            throw refuse(clientAddress, now, "Invitation belongs to another account, invitationId="
                    + usableInvitation.getInvitationId());
        }
        try (TenantScope tenantScope = TenantScope.open(usableInvitation.getTenantId())) {
            writeTransactionTemplate.executeWithoutResult(transactionStatus ->
                    activateMembershipOnly(usableInvitation, clientAddress, now));
        }
        log.info("Invitation accepted by signed-in account. userId={}, tenantId={}", usableInvitation.getUserId(),
                usableInvitation.getTenantId());
    }

    /**
     * Inside one transaction: use the invitation (the single UPDATE that decides a race) and activate the membership.
     * A step that changes no row means the invitation was not usable after all, and everything is rolled back.
     */
    private void activateMembershipOnly(UsableInvitationProjection usableInvitation, String clientAddress,
            Instant now) {
        if (invitationRepository.markAccepted(usableInvitation.getInvitationId(), now) != 1) {
            throw refuse(clientAddress, now, "Invitation already used when accepting invitationId="
                    + usableInvitation.getInvitationId());
        }
        if (tenantMembershipRepository.activateInvitedMembership(usableInvitation.getMembershipId(),
                MembershipStatus.INVITED, MembershipStatus.ACTIVE, now) != 1) {
            throw refuse(clientAddress, now, "Invitation does not match an invited membership, invitationId="
                    + usableInvitation.getInvitationId());
        }
        auditLogService.record(usableInvitation.getTenantId(), usableInvitation.getUserId(),
                AuditAction.INVITATION_ACCEPTED, AuditEntityType.INVITATION, usableInvitation.getInvitationId(),
                Map.of("membershipId", usableInvitation.getMembershipId().toString()));
    }

    /**
     * Refuses a password that is the buyer's own email address (ignoring case). The invitation stays usable
     * and the attempt is not counted as a token failure, because the token itself was valid.
     */
    private void assertPasswordIsNotTheEmail(String newPassword, UsableInvitationProjection usableInvitation) {
        Optional<String> accountEmail = readOnlyTransactionTemplate.execute(
                transactionStatus -> appUserRepository.findEmailById(usableInvitation.getUserId()));
        if (accountEmail.isPresent() && accountEmail.get().equalsIgnoreCase(newPassword)) {
            throw new BadRequestException(ErrorCode.PASSWORD_NOT_ALLOWED,
                    "Password refused: equals the account email, invitationId=" + usableInvitation.getInvitationId());
        }
    }

    /**
     * Inside one transaction: use the invitation (the single UPDATE that decides a race), set the
     * password and activate the account, then activate the membership. Any step that changes no row means
     * the invitation was not usable after all, and the whole transaction is rolled back.
     */
    private void activateAccount(UsableInvitationProjection usableInvitation, String newPasswordHash,
            String clientAddress, Instant now) {
        if (invitationRepository.markAccepted(usableInvitation.getInvitationId(), now) != 1) {
            throw refuse(clientAddress, now, "Invitation already used when accepting invitationId="
                    + usableInvitation.getInvitationId());
        }
        int activatedAccounts = appUserRepository.activateInvitedAccount(usableInvitation.getUserId(),
                newPasswordHash, AccountStatus.INVITED, AccountStatus.ACTIVE, now);
        int activatedMemberships = tenantMembershipRepository.activateInvitedMembership(
                usableInvitation.getMembershipId(), MembershipStatus.INVITED, MembershipStatus.ACTIVE, now);
        if (activatedAccounts != 1 || activatedMemberships != 1) {
            throw refuse(clientAddress, now, "Invitation does not match an invited account and membership, invitationId="
                    + usableInvitation.getInvitationId());
        }
        auditLogService.record(usableInvitation.getTenantId(), usableInvitation.getUserId(),
                AuditAction.INVITATION_ACCEPTED, AuditEntityType.INVITATION, usableInvitation.getInvitationId(),
                Map.of("membershipId", usableInvitation.getMembershipId().toString()));
    }

    /**
     * Counts the failure against the caller's address and builds the one answer every unusable token gets.
     */
    private BadRequestException refuse(String clientAddress, Instant now, String logMessage) {
        loginAttemptLimiter.recordFailure(clientAddress, THROTTLE_KEY_FOR_INVITATIONS, now);
        return new BadRequestException(ErrorCode.INVALID_INVITATION, logMessage);
    }
}
