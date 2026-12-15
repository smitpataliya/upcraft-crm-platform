package com.upcraft.crm.common.exception;

import com.upcraft.crm.common.enums.ErrorCode;

/**
 * Thrown when the caller is known but not allowed to do the requested thing (for example choosing
 * a business they do not belong to). The global handler turns it into a 403 problem+json.
 */
public class ForbiddenException extends RuntimeException {

    private final ErrorCode errorCode;

    /**
     * Creates the exception.
     *
     * @param errorCode the code returned to the client
     * @param logMessage detail for the server log, never sent to the client
     */
    public ForbiddenException(ErrorCode errorCode, String logMessage) {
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
