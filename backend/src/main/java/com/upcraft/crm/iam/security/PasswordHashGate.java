package com.upcraft.crm.iam.security;

import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;

import com.upcraft.crm.common.exception.TooManyRequestsException;
import com.upcraft.crm.iam.config.CrmSecurityProperties;

/**
 * Limits how many password hashes run at the same time. One Argon2id hash uses about 19 MiB of memory
 * and a full CPU core for about 55 ms, so an unlimited number of parallel logins could exhaust the
 * server. A login that cannot get a slot within the configured wait is refused with 429 instead of
 * queueing without end. Callers must not hold a database transaction while waiting here.
 */
@Component
public class PasswordHashGate {

    private static final long BUSY_RETRY_AFTER_SECONDS = 1L;

    private final Semaphore hashingSlots;
    private final Duration waitTimeout;

    /**
     * Creates the gate with the configured number of slots and wait time.
     *
     * @param crmSecurityProperties holds the slot count and the wait timeout
     */
    public PasswordHashGate(CrmSecurityProperties crmSecurityProperties) {
        this.hashingSlots = new Semaphore(crmSecurityProperties.passwordHashConcurrency(), true);
        this.waitTimeout = crmSecurityProperties.passwordHashWaitTimeout();
    }

    /**
     * Runs hashing work once a slot is free and gives the slot back afterwards.
     *
     * @param hashingWork the password check or hash to run
     * @param <ResultType> what the work returns
     * @return the result of the work
     * @throws TooManyRequestsException when no slot became free in time
     */
    public <ResultType> ResultType callBounded(Supplier<ResultType> hashingWork) {
        boolean hasSlot = acquireSlot();
        if (!hasSlot) {
            throw new TooManyRequestsException(BUSY_RETRY_AFTER_SECONDS, "All password hashing slots are busy");
        }
        try {
            return hashingWork.get();
        } finally {
            hashingSlots.release();
        }
    }

    /**
     * Waits up to the timeout for a free slot; an interrupted wait counts as no slot.
     */
    private boolean acquireSlot() {
        try {
            return hashingSlots.tryAcquire(waitTimeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException interruptedWait) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
