package com.upcraft.crm.iam.support;

import java.time.Duration;
import java.util.List;

import com.upcraft.crm.iam.config.CrmSecurityProperties;

/**
 * Builds {@link CrmSecurityProperties} for plain unit tests that do not start Spring. The values
 * match the production defaults unless a test passes its own.
 */
public final class TestSecurityProperties {

    private static final String TEST_SECRET = "unit-test-secret-that-is-at-least-32-characters-long";

    private TestSecurityProperties() {
    }

    /**
     * Returns the production default settings.
     *
     * @return default properties
     */
    public static CrmSecurityProperties defaults() {
        return with(10, 5, 4, Duration.ofMillis(500), Duration.ofSeconds(15));
    }

    /**
     * Returns the default settings with the throttling values a test wants to control.
     *
     * @param loginMaxFailuresPerAddress failures one address may make before it gets 429
     * @param maxFailedLoginAttempts wrong passwords one address may try on one account
     * @param passwordHashConcurrency parallel password hashes allowed
     * @param passwordHashWaitTimeout how long a hash waits for a free slot
     * @param sessionValidityCacheTtl how long a "valid" answer is reused
     * @return the properties
     */
    public static CrmSecurityProperties with(int loginMaxFailuresPerAddress, int maxFailedLoginAttempts,
            int passwordHashConcurrency, Duration passwordHashWaitTimeout, Duration sessionValidityCacheTtl) {
        return build(loginMaxFailuresPerAddress, maxFailedLoginAttempts, passwordHashConcurrency,
                passwordHashWaitTimeout, sessionValidityCacheTtl, Duration.ofSeconds(15));
    }

    /**
     * Returns the default settings with the page-rights cache lifetime a test wants to control.
     *
     * @param accessCacheTtl how long a member's remembered page rights are reused
     * @return the properties
     */
    public static CrmSecurityProperties withAccessCacheTtl(Duration accessCacheTtl) {
        return build(10, 5, 4, Duration.ofMillis(500), Duration.ofSeconds(15), accessCacheTtl);
    }

    /**
     * Builds the properties from every value a test may want to control.
     */
    private static CrmSecurityProperties build(int loginMaxFailuresPerAddress, int maxFailedLoginAttempts,
            int passwordHashConcurrency, Duration passwordHashWaitTimeout, Duration sessionValidityCacheTtl,
            Duration accessCacheTtl) {
        return new CrmSecurityProperties(TEST_SECRET, "issuer", "audience", Duration.ofMinutes(15),
                Duration.ofDays(14), "crm_refresh", "/api/v1/auth", true, "Strict", maxFailedLoginAttempts,
                Duration.ofMinutes(15), 30, 19456, 2, 1, List.of(), loginMaxFailuresPerAddress,
                Duration.ofMinutes(15), 1000, passwordHashConcurrency, passwordHashWaitTimeout,
                sessionValidityCacheTtl, 1000, 4096, Duration.ofDays(30), accessCacheTtl, 1000, 50);
    }
}
