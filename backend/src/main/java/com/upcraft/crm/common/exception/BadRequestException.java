package com.upcraft.crm.common.exception;

import com.upcraft.crm.common.enums.ErrorCode;

/**
 * Thrown when a request is well-formed but cannot be accepted for a reason the client may learn only in
 * general terms (for example an invitation link that is unknown, used, revoked or expired). The global
 * handler turns it into a 400 problem+json with the error code; the message is for logs only.
 */
public class BadRequestException extends RuntimeException {

    private final ErrorCode errorCode;

    /**
     * Creates the exception.
     *
     * @param errorCode the code returned to the client
     * @param logMessage detail for the server log, never sent to the client
     */
    public BadRequestException(ErrorCode errorCode, String logMessage) {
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
