package com.upcraft.crm.iam.service.impl;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.upcraft.crm.audit.enums.AuditAction;
import com.upcraft.crm.audit.enums.AuditEntityType;
import com.upcraft.crm.audit.service.AuditLogService;
import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.BadRequestException;
import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.common.exception.NotFoundException;
import com.upcraft.crm.common.exception.TooManyRequestsException;
import com.upcraft.crm.common.util.TokenHasher;
import com.upcraft.crm.common.util.UuidV7Generator;
import com.upcraft.crm.iam.access.CallerAccessCache;
import com.upcraft.crm.iam.config.CrmInvitationProperties;
import com.upcraft.crm.iam.config.CrmMemberProperties;
import com.upcraft.crm.iam.dto.request.InviteMemberRequestDTO;
import com.upcraft.crm.iam.dto.request.UpdateMemberRequestDTO;
import com.upcraft.crm.iam.dto.response.MemberInvitationResponseDTO;
import com.upcraft.crm.iam.dto.response.MemberResponseDTO;
import com.upcraft.crm.iam.entity.AppUserEntity;
import com.upcraft.crm.iam.entity.InvitationEntity;
import com.upcraft.crm.iam.entity.RoleEntity;
import com.upcraft.crm.iam.entity.TenantMembershipEntity;
import com.upcraft.crm.iam.enums.AccountStatus;
import com.upcraft.crm.iam.enums.MembershipStatus;
import com.upcraft.crm.iam.repository.AppUserRepository;
import com.upcraft.crm.iam.repository.InvitationRepository;
import com.upcraft.crm.iam.repository.InvitedAccountProjection;
import com.upcraft.crm.iam.repository.MemberRowProjection;
import com.upcraft.crm.iam.repository.RoleRepository;
import com.upcraft.crm.iam.repository.TenantMembershipRepository;
import com.upcraft.crm.iam.security.SessionValidityCache;
import com.upcraft.crm.iam.service.MemberService;
import com.upcraft.crm.notification.mail.InvitationEmail;
import com.upcraft.crm.notification.mail.InvitationEmailSender;

/**
 * Member management (ADR-0013). Every write runs in one transaction bound to the business (the request filter bound
 * it), writes its audit entry in the same transaction and, for a change of role or status, first locks the business's
 * Admin role row so two changes that could remove the last Admin are handled one after the other. After a role or
 * status change this server forgets the business's cached rights and sessions. The invitation email is sent after the
 * commit; a failed send never undoes the invitation, the answer just says it was not sent.
 */
@Slf4j
@Service
public class MemberServiceImpl implements MemberService {

    private static final Duration INVITATION_WINDOW = Duration.ofDays(1);
    private static final long INVITATION_LIMIT_RETRY_SECONDS = Duration.ofHours(1).toSeconds();
    private static final String FALLBACK_BUSINESS_NAME = "your business";
    private static final String LINK_TOKEN_SEPARATOR = "#";

    private final TenantMembershipRepository tenantMembershipRepository;
    private final RoleRepository roleRepository;
    private final InvitationRepository invitationRepository;
    private final AppUserRepository appUserRepository;
    private final AuditLogService auditLogService;
    private final CallerAccessCache callerAccessCache;
    private final SessionValidityCache sessionValidityCache;
    private final InvitationEmailSender invitationEmailSender;
    private final CrmInvitationProperties crmInvitationProperties;
    private final CrmMemberProperties crmMemberProperties;
    private final Clock applicationClock;
    private final TransactionTemplate readOnlyTransactionTemplate;
    private final TransactionTemplate writeTransactionTemplate;

    /**
     * Creates the service.
     *
     * @param tenantMembershipRepository reads and writes memberships
     * @param roleRepository reads roles and locks the Admin role
     * @param invitationRepository stores and revokes invitations
     * @param appUserRepository creates the account of a new member through the database function
     * @param auditLogService records every change
     * @param callerAccessCache forgotten for the business after a role or status change
     * @param sessionValidityCache forgotten for the business after a role or status change
     * @param invitationEmailSender delivers the invitation email
     * @param crmInvitationProperties holds how long an invitation is valid and the link of a new account
     * @param crmMemberProperties holds the member and invitation limits and the sign-in link
     * @param applicationClock the application clock
     * @param platformTransactionManager the tenant-aware transaction manager
     */
    public MemberServiceImpl(TenantMembershipRepository tenantMembershipRepository, RoleRepository roleRepository,
            InvitationRepository invitationRepository, AppUserRepository appUserRepository,
            AuditLogService auditLogService, CallerAccessCache callerAccessCache,
            SessionValidityCache sessionValidityCache, InvitationEmailSender invitationEmailSender,
            CrmInvitationProperties crmInvitationProperties, CrmMemberProperties crmMemberProperties,
            Clock applicationClock, PlatformTransactionManager platformTransactionManager) {
        this.tenantMembershipRepository = tenantMembershipRepository;
        this.roleRepository = roleRepository;
        this.invitationRepository = invitationRepository;
        this.appUserRepository = appUserRepository;
        this.auditLogService = auditLogService;
        this.callerAccessCache = callerAccessCache;
        this.sessionValidityCache = sessionValidityCache;
        this.invitationEmailSender = invitationEmailSender;
        this.crmInvitationProperties = crmInvitationProperties;
        this.crmMemberProperties = crmMemberProperties;
        this.applicationClock = applicationClock;
        this.readOnlyTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.readOnlyTransactionTemplate.setReadOnly(true);
        this.writeTransactionTemplate = new TransactionTemplate(platformTransactionManager);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<MemberResponseDTO> listMembers() {
        Instant now = applicationClock.instant();
        return readOnlyTransactionTemplate.execute(transactionStatus ->
                tenantMembershipRepository.listMembers(now).stream().map(this::toMemberResponse).toList());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public MemberInvitationResponseDTO inviteMember(InviteMemberRequestDTO inviteMemberRequestDTO, UUID actorUserId,
            UUID tenantId) {
        Instant now = applicationClock.instant();
        String invitationToken = TokenHasher.generateToken();
        InvitationOutcome invitationOutcome = executeMemberWrite(tenantId, false, () -> createInvitedMember(
                inviteMemberRequestDTO, actorUserId, tenantId, invitationToken, now));
        return new MemberInvitationResponseDTO(invitationOutcome.member(), deliver(invitationOutcome));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public MemberResponseDTO updateMember(UUID membershipId, UpdateMemberRequestDTO updateMemberRequestDTO,
            UUID actorUserId, UUID tenantId) {
        if (updateMemberRequestDTO.roleId() == null && updateMemberRequestDTO.status() == null) {
            throw new BadRequestException(ErrorCode.BAD_REQUEST, "Member update names no change");
        }
        if (updateMemberRequestDTO.status() == MembershipStatus.INVITED) {
            throw new BadRequestException(ErrorCode.BAD_REQUEST, "A member cannot be set back to INVITED here");
        }
        return executeMemberWrite(tenantId, true, () -> applyMemberChange(membershipId, updateMemberRequestDTO,
                actorUserId, tenantId));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public MemberInvitationResponseDTO resendInvitation(UUID membershipId, UUID actorUserId, UUID tenantId) {
        Instant now = applicationClock.instant();
        String invitationToken = TokenHasher.generateToken();
        InvitationOutcome invitationOutcome = executeMemberWrite(tenantId, false, () -> renewInvitation(
                membershipId, actorUserId, tenantId, invitationToken, now));
        return new MemberInvitationResponseDTO(invitationOutcome.member(), deliver(invitationOutcome));
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void revokeInvitation(UUID membershipId, UUID actorUserId, UUID tenantId) {
        Instant now = applicationClock.instant();
        executeMemberWrite(tenantId, true, () -> {
            TenantMembershipEntity membership = loadMembership(membershipId);
            if (membership.getMembershipStatus() != MembershipStatus.INVITED) {
                throw new ConflictException(ErrorCode.INVALID_MEMBER_STATE,
                        "Revoke refused: membership is " + membership.getMembershipStatus() + " membershipId="
                                + membershipId);
            }
            membership.setMembershipStatus(MembershipStatus.DISABLED);
            tenantMembershipRepository.saveAndFlush(membership);
            int revokedInvitations = invitationRepository.revokeOpenInvitations(membershipId, now);
            auditLogService.record(tenantId, actorUserId, AuditAction.MEMBER_INVITATION_REVOKED,
                    AuditEntityType.MEMBERSHIP, membershipId, Map.of("revokedInvitations", revokedInvitations));
            return null;
        });
    }

    /**
     * Runs a change in one write transaction, turns a lost optimistic-lock race into the 409 the Users screen expects,
     * and afterwards (when asked) makes this server forget the business's cached rights and sessions, after the commit
     * so a request that reads between the two cannot cache the old answer for long.
     */
    private <ResultType> ResultType executeMemberWrite(UUID tenantId, boolean forgetCaches,
            Supplier<ResultType> memberChange) {
        try {
            return writeTransactionTemplate.execute(transactionStatus -> memberChange.get());
        } catch (ObjectOptimisticLockingFailureException lostRace) {
            throw new ConflictException(ErrorCode.MEMBER_VERSION_CONFLICT, "Member changed concurrently");
        } finally {
            if (forgetCaches) {
                callerAccessCache.forgetBusiness(tenantId);
                sessionValidityCache.forgetBusiness(tenantId);
            }
        }
    }

    /**
     * Inside the write transaction: checks the limits and the role, creates (or finds) the account, stores the INVITED
     * membership and the invitation, and audits. Returns the member and the email to send after the commit.
     */
    private InvitationOutcome createInvitedMember(InviteMemberRequestDTO inviteMemberRequestDTO, UUID actorUserId,
            UUID tenantId, String invitationToken, Instant now) {
        if (tenantMembershipRepository.count() >= crmMemberProperties.maxMembersPerBusiness()) {
            throw new ConflictException(ErrorCode.MEMBER_LIMIT_REACHED, "Member limit reached");
        }
        assertInvitationBudget(now);
        RoleEntity roleEntity = loadRole(inviteMemberRequestDTO.roleId());
        String inviteeEmail = inviteMemberRequestDTO.email().trim().toLowerCase(Locale.ROOT);
        InvitedAccountProjection invitedAccount = appUserRepository.createInvitedAccount(
                UuidV7Generator.generate(now), inviteeEmail, inviteMemberRequestDTO.fullName().trim());
        if (tenantMembershipRepository.existsByUserId(invitedAccount.getUserId())) {
            throw new ConflictException(ErrorCode.MEMBER_ALREADY_EXISTS, "Invite refused: already a member");
        }
        TenantMembershipEntity membership = new TenantMembershipEntity();
        membership.setUserId(invitedAccount.getUserId());
        membership.setRoleId(roleEntity.getId());
        membership.setMembershipStatus(MembershipStatus.INVITED);
        try {
            tenantMembershipRepository.saveAndFlush(membership);
        } catch (DataIntegrityViolationException alreadyMember) {
            throw new ConflictException(ErrorCode.MEMBER_ALREADY_EXISTS, "Invite refused: already a member (index)");
        }
        InvitationEntity invitation = saveInvitation(membership, invitationToken, now);
        auditLogService.record(tenantId, actorUserId, AuditAction.MEMBER_INVITED, AuditEntityType.MEMBERSHIP,
                membership.getId(), Map.of("roleId", roleEntity.getId().toString(),
                        "invitationId", invitation.getId().toString()));
        boolean existingAccount = isExistingAccount(invitedAccount.getWasCreated(), invitedAccount.getAccountStatus());
        return new InvitationOutcome(readMember(membership.getId(), now),
                buildEmail(tenantId, inviteeEmail, invitationToken, invitation.getExpiresAt(), existingAccount));
    }

    /**
     * Inside the write transaction: checks the state, the cooldown and the daily budget, revokes the open invitations,
     * stores a new one (a member who was revoked before accepting becomes INVITED again) and audits.
     */
    private InvitationOutcome renewInvitation(UUID membershipId, UUID actorUserId, UUID tenantId,
            String invitationToken, Instant now) {
        TenantMembershipEntity membership = loadMembership(membershipId);
        MembershipStatus currentStatus = membership.getMembershipStatus();
        boolean everAccepted = invitationRepository.existsByMembershipIdAndAcceptedAtIsNotNull(membershipId);
        boolean canResend = currentStatus == MembershipStatus.INVITED
                || (currentStatus == MembershipStatus.DISABLED && !everAccepted);
        if (!canResend) {
            throw new ConflictException(ErrorCode.INVALID_MEMBER_STATE,
                    "Resend refused: membership is " + currentStatus + " membershipId=" + membershipId);
        }
        assertResendCooldown(membershipId, now);
        assertInvitationBudget(now);
        if (currentStatus == MembershipStatus.DISABLED) {
            membership.setMembershipStatus(MembershipStatus.INVITED);
            tenantMembershipRepository.saveAndFlush(membership);
        }
        int revokedInvitations = invitationRepository.revokeOpenInvitations(membershipId, now);
        InvitationEntity invitation = saveInvitation(membership, invitationToken, now);
        auditLogService.record(tenantId, actorUserId, AuditAction.MEMBER_INVITATION_RESENT, AuditEntityType.MEMBERSHIP,
                membershipId, Map.of("invitationId", invitation.getId().toString(),
                        "revokedInvitations", revokedInvitations));
        AppUserEntity account = appUserRepository.findById(membership.getUserId()).orElseThrow(
                () -> new NotFoundException(ErrorCode.RESOURCE_NOT_FOUND, "No account for membershipId="
                        + membershipId));
        boolean existingAccount = account.getAccountStatus() == AccountStatus.ACTIVE;
        return new InvitationOutcome(readMember(membershipId, now),
                buildEmail(tenantId, account.getEmail(), invitationToken, invitation.getExpiresAt(), existingAccount));
    }

    /**
     * Inside the write transaction: locks the Admin role, checks the version and the transition, applies the new role
     * and / or status, refuses a change that would leave no active Admin, and audits each part.
     */
    private MemberResponseDTO applyMemberChange(UUID membershipId, UpdateMemberRequestDTO updateMemberRequestDTO,
            UUID actorUserId, UUID tenantId) {
        Instant now = applicationClock.instant();
        RoleEntity adminRole = roleRepository.lockSystemRole().orElseThrow(
                () -> new NotFoundException(ErrorCode.RESOURCE_NOT_FOUND, "Business has no Admin role"));
        TenantMembershipEntity membership = loadMembership(membershipId);
        if (updateMemberRequestDTO.version() != membership.getVersion()) {
            throw new ConflictException(ErrorCode.MEMBER_VERSION_CONFLICT,
                    "Outdated member version. membershipId=" + membershipId);
        }
        MembershipStatus oldStatus = membership.getMembershipStatus();
        UUID oldRoleId = membership.getRoleId();
        MembershipStatus newStatus = updateMemberRequestDTO.status() == null ? oldStatus
                : updateMemberRequestDTO.status();
        UUID newRoleId = updateMemberRequestDTO.roleId() == null ? oldRoleId : updateMemberRequestDTO.roleId();
        if (newStatus != oldStatus) {
            assertStatusTransition(membershipId, oldStatus, newStatus);
        }
        if (!newRoleId.equals(oldRoleId)) {
            loadRole(newRoleId);
        }
        boolean wasActiveAdmin = oldStatus == MembershipStatus.ACTIVE && oldRoleId.equals(adminRole.getId());
        boolean staysActiveAdmin = newStatus == MembershipStatus.ACTIVE && newRoleId.equals(adminRole.getId());
        if (wasActiveAdmin && !staysActiveAdmin && tenantMembershipRepository.countByRoleIdAndMembershipStatus(
                adminRole.getId(), MembershipStatus.ACTIVE) <= 1) {
            throw new ConflictException(ErrorCode.LAST_ADMIN_REQUIRED,
                    "Change refused: last active Admin membershipId=" + membershipId);
        }
        if (newStatus == oldStatus && newRoleId.equals(oldRoleId)) {
            return readMember(membershipId, now);
        }
        membership.setRoleId(newRoleId);
        membership.setMembershipStatus(newStatus);
        try {
            tenantMembershipRepository.saveAndFlush(membership);
        } catch (DataIntegrityViolationException keptByDatabaseGuard) {
            throw new ConflictException(ErrorCode.LAST_ADMIN_REQUIRED,
                    "Change refused by the database guard. membershipId=" + membershipId);
        }
        auditMemberChange(tenantId, actorUserId, membershipId, oldRoleId, newRoleId, oldStatus, newStatus);
        return readMember(membershipId, now);
    }

    /**
     * Writes one audit entry for a role change and one for a status change, whichever happened.
     */
    private void auditMemberChange(UUID tenantId, UUID actorUserId, UUID membershipId, UUID oldRoleId,
            UUID newRoleId, MembershipStatus oldStatus, MembershipStatus newStatus) {
        if (!newRoleId.equals(oldRoleId)) {
            Map<String, Object> roleChange = new LinkedHashMap<>();
            roleChange.put("beforeRoleId", oldRoleId.toString());
            roleChange.put("afterRoleId", newRoleId.toString());
            auditLogService.record(tenantId, actorUserId, AuditAction.MEMBER_ROLE_CHANGED, AuditEntityType.MEMBERSHIP,
                    membershipId, roleChange);
        }
        if (newStatus != oldStatus) {
            AuditAction statusAction = newStatus == MembershipStatus.DISABLED ? AuditAction.MEMBER_DISABLED
                    : AuditAction.MEMBER_ENABLED;
            auditLogService.record(tenantId, actorUserId, statusAction, AuditEntityType.MEMBERSHIP, membershipId,
                    Map.of("beforeStatus", oldStatus.name(), "afterStatus", newStatus.name()));
        }
    }

    /**
     * Allows ACTIVE to DISABLED, and DISABLED to ACTIVE only for a person who accepted an invitation once; everything
     * else (an invited member is cancelled with revoke, a never-joined one is re-invited) is refused.
     */
    private void assertStatusTransition(UUID membershipId, MembershipStatus oldStatus, MembershipStatus newStatus) {
        boolean isDisable = oldStatus == MembershipStatus.ACTIVE && newStatus == MembershipStatus.DISABLED;
        boolean isEnable = oldStatus == MembershipStatus.DISABLED && newStatus == MembershipStatus.ACTIVE
                && invitationRepository.existsByMembershipIdAndAcceptedAtIsNotNull(membershipId);
        if (!isDisable && !isEnable) {
            throw new ConflictException(ErrorCode.INVALID_MEMBER_STATE,
                    "Status change refused: " + oldStatus + " to " + newStatus + " membershipId=" + membershipId);
        }
    }

    /**
     * Refuses when the business already created its daily number of invitations (invites and resends together).
     */
    private void assertInvitationBudget(Instant now) {
        long invitationsToday = invitationRepository.countByCreatedAtAfter(now.minus(INVITATION_WINDOW));
        if (invitationsToday >= crmMemberProperties.maxInvitationsPerBusinessPerDay()) {
            throw new TooManyRequestsException(ErrorCode.INVITATION_LIMIT_REACHED, INVITATION_LIMIT_RETRY_SECONDS,
                    "Daily invitation limit reached");
        }
    }

    /**
     * Refuses a resend that comes too soon after the member's newest invitation.
     */
    private void assertResendCooldown(UUID membershipId, Instant now) {
        invitationRepository.findLatestCreatedAt(membershipId).ifPresent(latestCreatedAt -> {
            Instant allowedAt = latestCreatedAt.plus(crmMemberProperties.resendCooldown());
            if (now.isBefore(allowedAt)) {
                throw new TooManyRequestsException(ErrorCode.RESEND_TOO_SOON,
                        Duration.between(now, allowedAt).toSeconds() + 1, "Resend too soon");
            }
        });
    }

    /**
     * Stores a new single-use invitation (only the hash of the token) for a membership.
     */
    private InvitationEntity saveInvitation(TenantMembershipEntity membership, String invitationToken, Instant now) {
        InvitationEntity invitation = new InvitationEntity();
        invitation.setMembershipId(membership.getId());
        invitation.setUserId(membership.getUserId());
        invitation.setTokenHash(TokenHasher.sha256Hex(invitationToken));
        invitation.setExpiresAt(now.plus(crmInvitationProperties.validity()));
        return invitationRepository.saveAndFlush(invitation);
    }

    /**
     * An invitee counts as "existing" (signs in to accept) only when the account already has a password, i.e. is ACTIVE.
     * A new account, or one still waiting for its first password elsewhere, gets the set-a-password link.
     */
    private boolean isExistingAccount(Boolean wasCreated, String accountStatus) {
        return !Boolean.TRUE.equals(wasCreated) && AccountStatus.ACTIVE.name().equals(accountStatus);
    }

    /**
     * Builds the email for an invitation, or null when the link address is not configured (nothing can be sent).
     */
    private InvitationEmail buildEmail(UUID tenantId, String inviteeEmail, String invitationToken,
            Instant expiresAt, boolean existingAccount) {
        String pageAddress = existingAccount ? crmMemberProperties.joinUrl() : crmInvitationProperties.acceptUrl();
        if (pageAddress == null || pageAddress.isBlank()) {
            log.warn("Invitation link address is not configured; the email cannot be built. existingAccount={}",
                    existingAccount);
            return null;
        }
        String businessName = tenantMembershipRepository.findBusinessName(tenantId).orElse(FALLBACK_BUSINESS_NAME);
        return new InvitationEmail(inviteeEmail, businessName,
                pageAddress + LINK_TOKEN_SEPARATOR + invitationToken, expiresAt, existingAccount);
    }

    /**
     * Sends the email after the commit. Returns false when there is nothing to send, mail is off or sending failed;
     * the failure is logged without the address or the link.
     */
    private boolean deliver(InvitationOutcome invitationOutcome) {
        if (invitationOutcome.invitationEmail() == null) {
            return false;
        }
        try {
            return invitationEmailSender.send(invitationOutcome.invitationEmail());
        } catch (RuntimeException sendFailure) {
            log.warn("Invitation email could not be sent. membershipId={}, reason={}",
                    invitationOutcome.member().id(), sendFailure.getClass().getSimpleName());
            return false;
        }
    }

    /**
     * Returns the membership, or 404 when it does not exist in this business (another business's member is hidden by
     * Row-Level Security and looks the same).
     */
    private TenantMembershipEntity loadMembership(UUID membershipId) {
        return tenantMembershipRepository.findById(membershipId).orElseThrow(
                () -> new NotFoundException(ErrorCode.RESOURCE_NOT_FOUND, "No such member. membershipId="
                        + membershipId));
    }

    /**
     * Returns the role, or 404 when it does not exist (or is deleted, or belongs to another business).
     */
    private RoleEntity loadRole(UUID roleId) {
        return roleRepository.findById(roleId).orElseThrow(
                () -> new NotFoundException(ErrorCode.RESOURCE_NOT_FOUND, "No such role. roleId=" + roleId));
    }

    /**
     * Reads one member in the shape of the list.
     */
    private MemberResponseDTO readMember(UUID membershipId, Instant now) {
        return tenantMembershipRepository.findMemberRow(membershipId, now).map(this::toMemberResponse).orElseThrow(
                () -> new NotFoundException(ErrorCode.RESOURCE_NOT_FOUND, "No such member. membershipId="
                        + membershipId));
    }

    /**
     * Turns a member row into the response. The name is shown only once the person has joined, because before that
     * it is whatever the inviting Admin typed.
     */
    private MemberResponseDTO toMemberResponse(MemberRowProjection memberRow) {
        boolean hasJoined = memberRow.getMembershipStatus() == MembershipStatus.ACTIVE
                || (memberRow.getAcceptedInvitationCount() != null && memberRow.getAcceptedInvitationCount() > 0);
        return new MemberResponseDTO(memberRow.getId(), memberRow.getEmail(),
                hasJoined ? memberRow.getFullName() : null, memberRow.getRoleId(), memberRow.getRoleName(),
                memberRow.getMembershipStatus(), memberRow.getInvitationExpiresAt(), memberRow.getLastLoginAt(),
                memberRow.getVersion());
    }

    /**
     * The result of an invite or a resend: the member, and the email to send once the transaction has committed.
     */
    private record InvitationOutcome(MemberResponseDTO member, InvitationEmail invitationEmail) {
    }
}
