package com.upcraft.crm.common.exception;

import com.upcraft.crm.common.enums.ErrorCode;

/**
 * Thrown when the request clashes with existing data (an email or business address that is already
 * taken). Today only the provisioning command throws it and prints the code; the HTTP handler (409)
 * is added together with the first endpoint that can raise it.
 */
public class ConflictException extends RuntimeException {

    private final ErrorCode errorCode;

    /**
     * Creates the exception.
     *
     * @param errorCode the code that names the clash
     * @param logMessage detail for the server log, never sent to a client
     */
    public ConflictException(ErrorCode errorCode, String logMessage) {
        super(logMessage);
        this.errorCode = errorCode;
    }

    /**
     * Returns the code that names the clash.
     *
     * @return the error code
     */
    public ErrorCode getErrorCode() {
        return errorCode;
    }
}
