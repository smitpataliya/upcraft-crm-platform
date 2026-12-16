package com.upcraft.crm.common.exception;

import com.upcraft.crm.common.enums.ErrorCode;

/**
 * Thrown when a caller is going too fast or the server is protecting itself from overload. The
 * global handler answers 429 with a Retry-After header and the error code carried here.
 */
public class TooManyRequestsException extends RuntimeException {

    private final long retryAfterSeconds;
    private final ErrorCode errorCode;

    /**
     * Creates the exception with the generic code {@link ErrorCode#TOO_MANY_REQUESTS}.
     *
     * @param retryAfterSeconds how long the caller should wait before trying again
     * @param logMessage detail for the server log, never sent to the client
     */
    public TooManyRequestsException(long retryAfterSeconds, String logMessage) {
        this(ErrorCode.TOO_MANY_REQUESTS, retryAfterSeconds, logMessage);
    }

    /**
     * Creates the exception with a specific 429 code.
     *
     * @param errorCode the code sent to the client (its status must be 429)
     * @param retryAfterSeconds how long the caller should wait before trying again
     * @param logMessage detail for the server log, never sent to the client
     */
    public TooManyRequestsException(ErrorCode errorCode, long retryAfterSeconds, String logMessage) {
        super(logMessage);
        this.errorCode = errorCode;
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

    /**
     * Returns the code the response carries.
     *
     * @return the error code
     */
    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
