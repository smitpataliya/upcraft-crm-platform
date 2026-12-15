package com.upcraft.crm.common.exception;

/**
 * Thrown when a caller is going too fast or the server is protecting itself from overload. The
 * global handler answers 429 with a Retry-After header.
 */
public class TooManyRequestsException extends RuntimeException {

    private final long retryAfterSeconds;

    /**
     * Creates the exception.
     *
     * @param retryAfterSeconds how long the caller should wait before trying again
     * @param logMessage detail for the server log, never sent to the client
     */
    public TooManyRequestsException(long retryAfterSeconds, String logMessage) {
        super(logMessage);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    /**
     * Returns the wait time for the Retry-After header.
     *
     * @return seconds to wait, at least 1
     */
    public long getRetryAfterSeconds() {
        return Math.max(1L, retryAfterSeconds);
    }
}
