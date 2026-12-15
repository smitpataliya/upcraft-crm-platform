package com.upcraft.crm.iam.security;

import java.time.Duration;
import java.time.Instant;

import org.springframework.stereotype.Component;

import com.upcraft.crm.common.exception.TooManyRequestsException;
import com.upcraft.crm.common.util.BoundedLruMap;
import com.upcraft.crm.iam.config.CrmSecurityProperties;

/**
 * Throttles wrong-password guessing in two ways, both counted in memory with a fixed size:
 * <ul>
 *   <li>per client address: too many failures from one address and every login from it is refused
 *       with 429 before any password is hashed, so a flood from one place cannot use up the server;</li>
 *   <li>per account and client address: after the configured number of wrong passwords, that address
 *       can no longer try that account for the lockout time. Someone else's attempts from another
 *       address do not lock the real owner out.</li>
 * </ul>
 * The counters live in this process only. With several server instances each keeps its own counts,
 * so the effective limit is the configured limit times the number of instances.
 */
@Component
public class LoginAttemptLimiter {

    private static final char KEY_SEPARATOR = '|';

    private final int maxFailuresPerAddress;
    private final Duration addressWindow;
    private final int maxFailuresPerAccountAndAddress;
    private final Duration accountAndAddressWindow;
    private final Object countersLock = new Object();
    private final BoundedLruMap<String, FailureWindow> failuresByAddress;
    private final BoundedLruMap<String, FailureWindow> failuresByAccountAndAddress;

    /**
     * Creates the limiter from the configured limits.
     *
     * @param crmSecurityProperties holds the limits, windows and the memory bound
     */
    public LoginAttemptLimiter(CrmSecurityProperties crmSecurityProperties) {
        this.maxFailuresPerAddress = crmSecurityProperties.loginMaxFailuresPerAddress();
        this.addressWindow = crmSecurityProperties.loginFailureWindow();
        this.maxFailuresPerAccountAndAddress = crmSecurityProperties.maxFailedLoginAttempts();
        this.accountAndAddressWindow = crmSecurityProperties.lockoutDuration();
        this.failuresByAddress = new BoundedLruMap<>(crmSecurityProperties.loginMaxTrackedAddresses());
        this.failuresByAccountAndAddress = new BoundedLruMap<>(crmSecurityProperties.loginMaxTrackedAddresses());
    }

    /**
     * Refuses the request when this address already made too many wrong attempts.
     *
     * @param clientAddress the address the request came from
     * @param now the current time
     * @throws TooManyRequestsException when the address is over its limit
     */
    public void assertAddressAllowed(String clientAddress, Instant now) {
        synchronized (countersLock) {
            FailureWindow addressFailures = failuresByAddress.get(clientAddress);
            if (isOverLimit(addressFailures, maxFailuresPerAddress, addressWindow, now)) {
                throw new TooManyRequestsException(secondsUntilWindowEnds(addressFailures, addressWindow, now),
                        "Login address is over the failed-attempt limit");
            }
        }
    }

    /**
     * Tells whether this address may no longer try this account.
     *
     * @param clientAddress the address the request came from
     * @param normalizedEmail the trimmed, lower-cased email that was tried
     * @param now the current time
     * @return true when the pair is locked out
     */
    public boolean isAccountLockedForAddress(String clientAddress, String normalizedEmail, Instant now) {
        synchronized (countersLock) {
            return isOverLimit(failuresByAccountAndAddress.get(buildPairKey(clientAddress, normalizedEmail)),
                    maxFailuresPerAccountAndAddress, accountAndAddressWindow, now);
        }
    }

    /**
     * Counts one failed attempt (wrong password, unknown email, or an account that cannot log in).
     *
     * @param clientAddress the address the request came from
     * @param normalizedEmail the trimmed, lower-cased email that was tried
     * @param now the current time
     */
    public void recordFailure(String clientAddress, String normalizedEmail, Instant now) {
        synchronized (countersLock) {
            increment(failuresByAddress, clientAddress, addressWindow, now);
            increment(failuresByAccountAndAddress, buildPairKey(clientAddress, normalizedEmail),
                    accountAndAddressWindow, now);
        }
    }

    /**
     * Adds one failure to a counter, starting a new window when the old one has ended.
     */
    private void increment(BoundedLruMap<String, FailureWindow> counters, String key, Duration window, Instant now) {
        FailureWindow existingWindow = counters.get(key);
        boolean isWindowRunning = existingWindow != null && now.isBefore(existingWindow.startedAt().plus(window));
        counters.put(key, isWindowRunning
                ? new FailureWindow(existingWindow.startedAt(), existingWindow.failureCount() + 1)
                : new FailureWindow(now, 1));
    }

    /**
     * True when the window is still running and its count reached the limit.
     */
    private boolean isOverLimit(FailureWindow failureWindow, int limit, Duration window, Instant now) {
        return failureWindow != null
                && now.isBefore(failureWindow.startedAt().plus(window))
                && failureWindow.failureCount() >= limit;
    }

    /**
     * Seconds the caller should wait before the window ends (at least one).
     */
    private long secondsUntilWindowEnds(FailureWindow failureWindow, Duration window, Instant now) {
        return Duration.between(now, failureWindow.startedAt().plus(window)).toSeconds() + 1;
    }

    /**
     * Joins address and email into one counter key.
     */
    private String buildPairKey(String clientAddress, String normalizedEmail) {
        return clientAddress + KEY_SEPARATOR + normalizedEmail;
    }

    /**
     * Failures counted since a window started.
     *
     * @param startedAt when the first failure of the window happened
     * @param failureCount failures so far in the window
     */
    private record FailureWindow(Instant startedAt, int failureCount) {
    }
}
