package com.upcraft.crm.iam.security;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.upcraft.crm.iam.enums.AccountStatus;
import com.upcraft.crm.iam.repository.ActiveMembershipProjection;
import com.upcraft.crm.iam.repository.RefreshTokenRepository;
import com.upcraft.crm.iam.repository.TenantMembershipRepository;

/**
 * Decides on every authenticated request whether the access token still belongs to a live session:
 * the login session is not revoked, expired or reused, the account is still ACTIVE, and the business
 * in the token is still one of the account's active businesses. Without this check a signed token
 * would keep working for its full lifetime after logout, after an administrator disables the account,
 * or after the user is removed from the business. A short cache keeps the database load low.
 */
@Component
public class SessionValidityChecker {

    private final RefreshTokenRepository refreshTokenRepository;
    private final TenantMembershipRepository tenantMembershipRepository;
    private final SessionValidityCache sessionValidityCache;
    private final Clock applicationClock;
    private final TransactionTemplate readOnlyTransactionTemplate;

    /**
     * Creates the checker.
     *
     * @param refreshTokenRepository reads the session rows
     * @param tenantMembershipRepository reads the account's active businesses
     * @param sessionValidityCache remembers recent "valid" answers
     * @param applicationClock the application clock
     * @param platformTransactionManager used for the read-only transaction around the checks
     */
    public SessionValidityChecker(RefreshTokenRepository refreshTokenRepository,
            TenantMembershipRepository tenantMembershipRepository, SessionValidityCache sessionValidityCache,
            Clock applicationClock, PlatformTransactionManager platformTransactionManager) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.tenantMembershipRepository = tenantMembershipRepository;
        this.sessionValidityCache = sessionValidityCache;
        this.applicationClock = applicationClock;
        this.readOnlyTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.readOnlyTransactionTemplate.setReadOnly(true);
    }

    /**
     * Checks that the caller's session, account and business are all still valid.
     *
     * @param authenticatedUser the caller read from the verified token
     * @return true when the request may continue
     */
    public boolean isSessionValid(AuthenticatedUser authenticatedUser) {
        if (sessionValidityCache.isKnownValid(authenticatedUser.sessionId(), authenticatedUser.tenantId())) {
            return true;
        }
        Boolean isValid = readOnlyTransactionTemplate.execute(transactionStatus ->
                hasLiveSession(authenticatedUser) && isStillMemberOfTenant(authenticatedUser));
        if (Boolean.TRUE.equals(isValid)) {
            sessionValidityCache.remember(authenticatedUser.sessionId(), authenticatedUser.tenantId());
            return true;
        }
        return false;
    }

    /**
     * The session has an unused, unrevoked, unexpired token and its account is ACTIVE.
     */
    private boolean hasLiveSession(AuthenticatedUser authenticatedUser) {
        return refreshTokenRepository.existsLiveSession(authenticatedUser.sessionId(), authenticatedUser.userId(),
                AccountStatus.ACTIVE, applicationClock.instant());
    }

    /**
     * When the token names a business, the account must still be an active member of it.
     */
    private boolean isStillMemberOfTenant(AuthenticatedUser authenticatedUser) {
        UUID tenantId = authenticatedUser.tenantId();
        if (tenantId == null) {
            return true;
        }
        List<ActiveMembershipProjection> activeMemberships =
                tenantMembershipRepository.findActiveMemberships(authenticatedUser.userId());
        return activeMemberships.stream()
                .anyMatch(activeMembership -> tenantId.equals(activeMembership.getTenantId()));
    }
}
