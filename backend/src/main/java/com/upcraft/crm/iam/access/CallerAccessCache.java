package com.upcraft.crm.iam.access;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.upcraft.crm.common.util.BoundedLruMap;
import com.upcraft.crm.iam.config.CrmSecurityProperties;

/**
 * Remembers for a few seconds what each member of each business may do, so the database is not asked on every
 * request (doc 10 rule 10, ADR-0012). A change made on this server forgets the whole business at once; on
 * another server instance it applies after at most the configured time-to-live. The cache is bounded in size and
 * a time-to-live of zero turns it off. The key holds the business, so one business can never be served another's
 * rights.
 */
@Component
public class CallerAccessCache {

    private final Clock applicationClock;
    private final Duration timeToLive;
    private final Object cacheLock = new Object();
    private final BoundedLruMap<MemberKey, CachedAccess> cachedAccessByMember;

    /**
     * Creates the cache from the configured lifetime and size bound.
     *
     * @param crmSecurityProperties holds the time-to-live and the most members remembered
     * @param applicationClock the clock used for expiry
     */
    public CallerAccessCache(CrmSecurityProperties crmSecurityProperties, Clock applicationClock) {
        this.applicationClock = applicationClock;
        this.timeToLive = crmSecurityProperties.accessCacheTtl();
        this.cachedAccessByMember = new BoundedLruMap<>(crmSecurityProperties.accessCacheMaxEntries());
    }

    /**
     * Returns the remembered rights of a member, when still fresh.
     *
     * @param tenantId the business
     * @param userId the member
     * @return the rights, or empty when nothing fresh is remembered
     */
    public Optional<CallerAccess> find(UUID tenantId, UUID userId) {
        MemberKey memberKey = new MemberKey(tenantId, userId);
        synchronized (cacheLock) {
            CachedAccess cachedAccess = cachedAccessByMember.get(memberKey);
            if (cachedAccess == null) {
                return Optional.empty();
            }
            if (!cachedAccess.validUntil().isAfter(applicationClock.instant())) {
                cachedAccessByMember.remove(memberKey);
                return Optional.empty();
            }
            return Optional.of(cachedAccess.callerAccess());
        }
    }

    /**
     * Remembers the rights of a member.
     *
     * @param tenantId the business
     * @param userId the member
     * @param callerAccess the rights just read from the database
     */
    public void remember(UUID tenantId, UUID userId, CallerAccess callerAccess) {
        if (timeToLive.isZero()) {
            return;
        }
        synchronized (cacheLock) {
            cachedAccessByMember.put(new MemberKey(tenantId, userId),
                    new CachedAccess(callerAccess, applicationClock.instant().plus(timeToLive)));
        }
    }

    /**
     * Forgets every member of one business, called after a role or matrix change on this server.
     *
     * @param tenantId the business whose remembered rights are dropped
     */
    public void forgetBusiness(UUID tenantId) {
        synchronized (cacheLock) {
            cachedAccessByMember.keySet().removeIf(memberKey -> memberKey.tenantId().equals(tenantId));
        }
    }

    /**
     * Cache key: one member of one business.
     */
    private record MemberKey(UUID tenantId, UUID userId) {
    }

    /**
     * One remembered answer and when it stops being trusted.
     */
    private record CachedAccess(CallerAccess callerAccess, Instant validUntil) {
    }
}
