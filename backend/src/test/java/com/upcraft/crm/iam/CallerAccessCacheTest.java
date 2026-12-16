package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.upcraft.crm.iam.access.AccessLevel;
import com.upcraft.crm.iam.access.CallerAccess;
import com.upcraft.crm.iam.access.CallerAccessCache;
import com.upcraft.crm.iam.access.PageCode;
import com.upcraft.crm.iam.access.PagePermission;
import com.upcraft.crm.iam.support.TestSecurityProperties;

/**
 * A-4 (the bound): remembered page rights are reused only briefly, only for the same member of the same business,
 * and one business can be forgotten at once. This is what limits how long a change made on another server instance
 * can go unseen (the configured lifetime, 15 seconds by default). A lifetime of zero turns the cache off.
 */
class CallerAccessCacheTest {

    private static final Instant START = Instant.parse("2026-12-16T10:00:00Z");
    private static final Duration TTL = Duration.ofSeconds(15);

    private final UUID tenantId = UUID.randomUUID();
    private final UUID otherTenantId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final CallerAccess callerAccess = new CallerAccess(UUID.randomUUID(), "Sales", false, 3,
            Map.of(PageCode.LEADS, new PagePermission(true, false)));
    private Instant currentTime = START;
    private final Clock movableClock = new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return currentTime;
        }
    };

    // The answer is reused until the lifetime ends, and a stale answer is dropped, so a change is seen by then.
    @Test
    void find_whenRemembered_holdsUntilTheLifetimeEnds() {
        CallerAccessCache callerAccessCache = buildCache(TTL);
        callerAccessCache.remember(tenantId, userId, callerAccess);

        assertThat(callerAccessCache.find(tenantId, userId)).contains(callerAccess);
        currentTime = START.plus(TTL).minusSeconds(1);
        assertThat(callerAccessCache.find(tenantId, userId)).contains(callerAccess);
        currentTime = START.plus(TTL).plusSeconds(1);
        assertThat(callerAccessCache.find(tenantId, userId)).isEmpty();
    }

    // The key holds the business: the same account id in another business gets nothing.
    @Test
    void find_whenAskedForAnotherBusiness_returnsNothing() {
        CallerAccessCache callerAccessCache = buildCache(TTL);
        callerAccessCache.remember(tenantId, userId, callerAccess);

        assertThat(callerAccessCache.find(otherTenantId, userId)).isEmpty();
        assertThat(callerAccessCache.find(tenantId, UUID.randomUUID())).isEmpty();
    }

    // A change made on this server forgets the whole business at once and leaves other businesses alone.
    @Test
    void forgetBusiness_whenCalled_dropsOnlyThatBusiness() {
        CallerAccessCache callerAccessCache = buildCache(TTL);
        callerAccessCache.remember(tenantId, userId, callerAccess);
        callerAccessCache.remember(otherTenantId, userId, callerAccess);

        callerAccessCache.forgetBusiness(tenantId);

        assertThat(callerAccessCache.find(tenantId, userId)).isEmpty();
        assertThat(callerAccessCache.find(otherTenantId, userId)).contains(callerAccess);
    }

    // With a lifetime of zero nothing is ever remembered.
    @Test
    void remember_whenLifetimeIsZero_remembersNothing() {
        CallerAccessCache callerAccessCache = buildCache(Duration.ZERO);

        callerAccessCache.remember(tenantId, userId, callerAccess);

        assertThat(callerAccessCache.find(tenantId, userId)).isEmpty();
    }

    // The Admin role holds every page, and a role holds nothing on a page it has no row for.
    @Test
    void callerAccess_whenSystemRoleOrMissingRow_decidesAsDoc10Says() {
        CallerAccess adminAccess = new CallerAccess(UUID.randomUUID(), "ADMIN", true, 0, Map.of());

        assertThat(adminAccess.allows(PageCode.USERS, AccessLevel.WRITE)).isTrue();
        assertThat(callerAccess.allows(PageCode.LEADS, AccessLevel.READ)).isTrue();
        assertThat(callerAccess.allows(PageCode.LEADS, AccessLevel.WRITE)).isFalse();
        assertThat(callerAccess.allows(PageCode.DEALS, AccessLevel.READ)).isFalse();
    }

    /**
     * Builds a cache with the given lifetime and the movable clock.
     */
    private CallerAccessCache buildCache(Duration timeToLive) {
        return new CallerAccessCache(TestSecurityProperties.withAccessCacheTtl(timeToLive), movableClock);
    }
}
