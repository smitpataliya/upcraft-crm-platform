package com.upcraft.crm.common.exception;

import com.upcraft.crm.common.enums.ErrorCode;

/**
 * Thrown when the caller could not be authenticated (wrong credentials, bad or reused refresh
 * token). The global handler turns it into a 401 problem+json with the error code. The message is
 * for logs only; the response uses the generic title of the code so nothing about the account leaks.
 */
public class UnauthorizedException extends RuntimeException {

    private final ErrorCode errorCode;

    /**
     * Creates the exception.
     *
     * @param errorCode the code returned to the client
     * @param logMessage detail for the server log, never sent to the client
     */
    public UnauthorizedException(ErrorCode errorCode, String logMessage) {
        super(logMessage);
        this.errorCode = errorCode;
    }

    /**
     * Returns the code for the client response.
     *
     * @return the error code
     */
    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
