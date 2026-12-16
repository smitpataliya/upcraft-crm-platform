package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.upcraft.crm.iam.security.SessionValidityCache;
import com.upcraft.crm.iam.support.TestSecurityProperties;

/**
 * Review finding 4: a "session is valid" answer is reused only briefly, only for the same business,
 * and can be removed at once; a lifetime of zero turns the cache off.
 */
class SessionValidityCacheTest {

    private static final Instant START = Instant.parse("2026-12-15T10:00:00Z");
    private static final Duration TTL = Duration.ofSeconds(15);

    private final UUID sessionId = UUID.randomUUID();
    private final UUID tenantId = UUID.randomUUID();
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

    // A remembered answer is used until it expires, and not for another business.
    @Test
    void isKnownValid_whenRemembered_holdsUntilExpiryAndOnlyForSameBusiness() {
        SessionValidityCache sessionValidityCache = buildCache(TTL);
        sessionValidityCache.remember(sessionId, tenantId);

        assertThat(sessionValidityCache.isKnownValid(sessionId, tenantId)).isTrue();
        assertThat(sessionValidityCache.isKnownValid(sessionId, UUID.randomUUID())).isFalse();
        currentTime = START.plus(TTL).plusSeconds(1);
        assertThat(sessionValidityCache.isKnownValid(sessionId, tenantId)).isFalse();
    }

    // Revoking a session removes its answer immediately.
    @Test
    void forget_whenSessionRevoked_removesTheAnswerAtOnce() {
        SessionValidityCache sessionValidityCache = buildCache(TTL);
        sessionValidityCache.remember(sessionId, tenantId);

        sessionValidityCache.forget(sessionId);

        assertThat(sessionValidityCache.isKnownValid(sessionId, tenantId)).isFalse();
    }

    // Users step, review finding 2: disabling or re-roling a member drops every remembered session of that business only.
    @Test
    void forgetBusiness_whenMemberChanged_removesOnlyThatBusinesssSessions() {
        SessionValidityCache sessionValidityCache = buildCache(TTL);
        UUID otherSessionId = UUID.randomUUID();
        UUID otherTenantId = UUID.randomUUID();
        sessionValidityCache.remember(sessionId, tenantId);
        sessionValidityCache.remember(otherSessionId, otherTenantId);

        sessionValidityCache.forgetBusiness(tenantId);

        assertThat(sessionValidityCache.isKnownValid(sessionId, tenantId)).isFalse();
        assertThat(sessionValidityCache.isKnownValid(otherSessionId, otherTenantId)).isTrue();
    }

    // With a lifetime of zero nothing is ever remembered.
    @Test
    void remember_whenLifetimeIsZero_remembersNothing() {
        SessionValidityCache sessionValidityCache = buildCache(Duration.ZERO);

        sessionValidityCache.remember(sessionId, tenantId);

        assertThat(sessionValidityCache.isKnownValid(sessionId, tenantId)).isFalse();
    }

    /**
     * Builds a cache with the given lifetime and the movable clock.
     */
    private SessionValidityCache buildCache(Duration timeToLive) {
        return new SessionValidityCache(
                TestSecurityProperties.with(10, 5, 4, Duration.ofMillis(500), timeToLive), movableClock);
    }
}
