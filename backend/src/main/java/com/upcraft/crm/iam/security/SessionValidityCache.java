package com.upcraft.crm.iam.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.upcraft.crm.common.util.BoundedLruMap;
import com.upcraft.crm.iam.config.CrmSecurityProperties;

/**
 * Remembers for a few seconds that a login session was just checked and found valid, so the database
 * is not asked on every request. Only "valid" answers are kept, never "invalid". A logout or a
 * revocation on this server removes the entry at once; on another server instance a change takes
 * effect after at most the configured time-to-live. A time-to-live of zero turns the cache off.
 */
@Component
public class SessionValidityCache {

    private final Clock applicationClock;
    private final Duration timeToLive;
    private final Object cacheLock = new Object();
    private final BoundedLruMap<UUID, CachedSession> validSessions;

    /**
     * Creates the cache from the configured lifetime and size bound.
     *
     * @param crmSecurityProperties holds the time-to-live and the most sessions remembered
     * @param applicationClock the clock used for expiry
     */
    public SessionValidityCache(CrmSecurityProperties crmSecurityProperties, Clock applicationClock) {
        this.applicationClock = applicationClock;
        this.timeToLive = crmSecurityProperties.sessionValidityCacheTtl();
        this.validSessions = new BoundedLruMap<>(crmSecurityProperties.sessionValidityCacheMaxEntries());
    }

    /**
     * Tells whether this session was recently confirmed valid for this business.
     *
     * @param sessionId the login session
     * @param tenantId the business in the access token, or null
     * @return true when a fresh "valid" answer for exactly this session and business is remembered
     */
    public boolean isKnownValid(UUID sessionId, UUID tenantId) {
        synchronized (cacheLock) {
            CachedSession cachedSession = validSessions.get(sessionId);
            if (cachedSession == null) {
                return false;
            }
            if (!cachedSession.validUntil().isAfter(applicationClock.instant())) {
                validSessions.remove(sessionId);
                return false;
            }
            return Objects.equals(cachedSession.tenantId(), tenantId);
        }
    }

    /**
     * Remembers that the session was just confirmed valid for this business.
     *
     * @param sessionId the login session
     * @param tenantId the business in the access token, or null
     */
    public void remember(UUID sessionId, UUID tenantId) {
        if (timeToLive.isZero()) {
            return;
        }
        synchronized (cacheLock) {
            validSessions.put(sessionId, new CachedSession(tenantId, applicationClock.instant().plus(timeToLive)));
        }
    }

    /**
     * Forgets a session, called when it is revoked or logged out.
     *
     * @param sessionId the login session
     */
    public void forget(UUID sessionId) {
        synchronized (cacheLock) {
            validSessions.remove(sessionId);
        }
    }

    /**
     * Forgets every remembered session of one business, called when a member of that business is disabled or
     * changes role on this server. The next request of each session is checked against the database again.
     *
     * @param tenantId the business whose remembered sessions are dropped
     */
    public void forgetBusiness(UUID tenantId) {
        synchronized (cacheLock) {
            validSessions.values().removeIf(cachedSession -> Objects.equals(cachedSession.tenantId(), tenantId));
        }
    }

    /**
     * One remembered answer.
     *
     * @param tenantId the business the answer was for
     * @param validUntil when the answer stops being trusted
     */
    private record CachedSession(UUID tenantId, Instant validUntil) {
    }
}
