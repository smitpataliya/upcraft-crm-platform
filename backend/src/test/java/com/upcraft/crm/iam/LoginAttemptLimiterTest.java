package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

import com.upcraft.crm.common.exception.TooManyRequestsException;
import com.upcraft.crm.iam.security.LoginAttemptLimiter;
import com.upcraft.crm.iam.support.TestSecurityProperties;

/**
 * Review finding 1 and 2: failures are counted per address and per (account, address), the windows
 * end by themselves, and one address can never lock another address out of an account.
 */
class LoginAttemptLimiterTest {

    private static final Instant START = Instant.parse("2026-12-15T10:00:00Z");
    private static final String ATTACKER_ADDRESS = "203.0.113.5";
    private static final String OWNER_ADDRESS = "198.51.100.7";
    private static final String OWNER_EMAIL = "owner@example.test";

    private final LoginAttemptLimiter loginAttemptLimiter = new LoginAttemptLimiter(
            TestSecurityProperties.with(4, 2, 4, Duration.ofMillis(500), Duration.ofSeconds(15)));

    // After the limit of wrong passwords, only that address is locked out of that account.
    @Test
    void isAccountLockedForAddress_whenLimitReached_locksOnlyThatAddress() {
        loginAttemptLimiter.recordFailure(ATTACKER_ADDRESS, OWNER_EMAIL, START);
        assertThat(loginAttemptLimiter.isAccountLockedForAddress(ATTACKER_ADDRESS, OWNER_EMAIL, START)).isFalse();
        loginAttemptLimiter.recordFailure(ATTACKER_ADDRESS, OWNER_EMAIL, START);

        assertThat(loginAttemptLimiter.isAccountLockedForAddress(ATTACKER_ADDRESS, OWNER_EMAIL, START)).isTrue();
        assertThat(loginAttemptLimiter.isAccountLockedForAddress(OWNER_ADDRESS, OWNER_EMAIL, START)).isFalse();
    }

    // The lock ends once the window has passed.
    @Test
    void isAccountLockedForAddress_afterWindow_unlocks() {
        loginAttemptLimiter.recordFailure(ATTACKER_ADDRESS, OWNER_EMAIL, START);
        loginAttemptLimiter.recordFailure(ATTACKER_ADDRESS, OWNER_EMAIL, START);

        assertThat(loginAttemptLimiter.isAccountLockedForAddress(
                ATTACKER_ADDRESS, OWNER_EMAIL, START.plus(Duration.ofMinutes(16)))).isFalse();
    }

    // An address over its limit is refused with a wait time; other addresses are not affected.
    @Test
    void assertAddressAllowed_whenOverLimit_throwsWithRetryAfterForThatAddressOnly() {
        for (int attempt = 0; attempt < 4; attempt++) {
            loginAttemptLimiter.recordFailure(ATTACKER_ADDRESS, "user" + attempt + "@example.test", START);
        }

        assertThatThrownBy(() -> loginAttemptLimiter.assertAddressAllowed(ATTACKER_ADDRESS, START))
                .isInstanceOfSatisfying(TooManyRequestsException.class,
                        tooManyRequestsException -> assertThat(tooManyRequestsException.getRetryAfterSeconds())
                                .isBetween(1L, Duration.ofMinutes(15).toSeconds() + 1));
        loginAttemptLimiter.assertAddressAllowed(OWNER_ADDRESS, START);
        loginAttemptLimiter.assertAddressAllowed(ATTACKER_ADDRESS, START.plus(Duration.ofMinutes(16)));
    }
}
