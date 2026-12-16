package com.upcraft.crm.common.exception;

import com.upcraft.crm.common.enums.ErrorCode;

/**
 * Thrown when the thing asked for does not exist, or exists in another business (Row-Level Security hides it, so
 * the two cases look the same on purpose). The global handler turns it into a 404 problem+json.
 */
public class NotFoundException extends RuntimeException {

    private final ErrorCode errorCode;

    /**
     * Creates the exception.
     *
     * @param errorCode the code returned to the client
     * @param logMessage detail for the server log, never sent to the client
     */
    public NotFoundException(ErrorCode errorCode, String logMessage) {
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
