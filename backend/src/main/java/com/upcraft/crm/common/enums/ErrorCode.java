package com.upcraft.crm.common.enums;

import org.springframework.http.HttpStatus;

/**
 * Stable machine-readable error codes returned in the {@code code} member of every problem+json
 * response (ADR-0010). Clients switch on the code, never on the message text. The code string is the
 * constant's name, so it can never drift from the enum.
 */
public enum ErrorCode {

    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Validation failed"),
    UNAUTHENTICATED(HttpStatus.UNAUTHORIZED, "Authentication required"),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid email or password"),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "Session expired"),
    ACCESS_DENIED(HttpStatus.FORBIDDEN, "Access denied"),
    NO_ACTIVE_BUSINESS(HttpStatus.FORBIDDEN, "No active business for this account"),
    NOT_A_MEMBER(HttpStatus.FORBIDDEN, "Not a member of this business"),
    TENANT_NOT_SELECTED(HttpStatus.FORBIDDEN, "Choose a business first"),
    BAD_REQUEST(HttpStatus.BAD_REQUEST, "Bad request"),
    INVALID_INVITATION(HttpStatus.BAD_REQUEST, "Invitation link is not valid"),
    PASSWORD_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "Choose a different password"),
    NO_PENDING_INVITATION(HttpStatus.CONFLICT, "No business is waiting for its Admin to accept"),
    EMAIL_ALREADY_REGISTERED(HttpStatus.CONFLICT, "Email already has an account"),
    SLUG_ALREADY_TAKEN(HttpStatus.CONFLICT, "Business address is already taken"),
    PAGE_NOT_GRANTABLE(HttpStatus.BAD_REQUEST, "This page can only be used by the Admin role"),
    INVALID_ACCESS_MATRIX(HttpStatus.BAD_REQUEST, "The access settings are not valid"),
    ROLE_NAME_TAKEN(HttpStatus.CONFLICT, "A role with this name already exists"),
    ROLE_IN_USE(HttpStatus.CONFLICT, "The role is still assigned to users"),
    ROLE_VERSION_CONFLICT(HttpStatus.CONFLICT, "The role was changed by someone else, reload it"),
    SYSTEM_ROLE_READ_ONLY(HttpStatus.CONFLICT, "The Admin role cannot be changed"),
    ROLE_LIMIT_REACHED(HttpStatus.CONFLICT, "The business has reached its maximum number of roles"),
    MEMBER_ALREADY_EXISTS(HttpStatus.CONFLICT, "This email already belongs to a member of the business"),
    MEMBER_VERSION_CONFLICT(HttpStatus.CONFLICT, "The member was changed by someone else, reload the list"),
    LAST_ADMIN_REQUIRED(HttpStatus.CONFLICT, "The business must keep at least one active Admin"),
    INVALID_MEMBER_STATE(HttpStatus.CONFLICT, "This action is not possible in the member's current state"),
    MEMBER_LIMIT_REACHED(HttpStatus.CONFLICT, "The business has reached its maximum number of members"),
    INVITATION_LIMIT_REACHED(HttpStatus.TOO_MANY_REQUESTS, "Too many invitations today, try again later"),
    RESEND_TOO_SOON(HttpStatus.TOO_MANY_REQUESTS, "An invitation was sent a moment ago, wait before resending"),
    BUSINESS_VERSION_CONFLICT(HttpStatus.CONFLICT, "The business was changed by someone else, reload it"),
    BUSINESS_HAS_CONTACTS(HttpStatus.CONFLICT, "The business still has contacts"),
    BUSINESS_INACTIVE(HttpStatus.CONFLICT, "The business is inactive"),
    BUSINESS_LIMIT_REACHED(HttpStatus.CONFLICT, "The workspace has reached its maximum number of businesses"),
    CONTACT_VERSION_CONFLICT(HttpStatus.CONFLICT, "The contact was changed by someone else, reload it"),
    CONTACT_LIMIT_REACHED(HttpStatus.CONFLICT, "The workspace has reached its maximum number of contacts"),
    MASTER_TYPE_NOT_FOUND(HttpStatus.NOT_FOUND, "No such list"),
    MASTER_ITEM_VERSION_CONFLICT(HttpStatus.CONFLICT, "The list item was changed by someone else, reload it"),
    MASTER_ITEM_CODE_TAKEN(HttpStatus.CONFLICT, "An item with this code already exists in the list"),
    MASTER_ITEM_IN_USE(HttpStatus.CONFLICT, "The list item is still used, deactivate it instead"),
    MASTER_ITEM_LAST_IN_CATEGORY(HttpStatus.CONFLICT, "At least one active item must stay in this category"),
    MASTER_ITEM_LIMIT_REACHED(HttpStatus.CONFLICT, "The list has reached its maximum number of items"),
    MASTER_ITEM_SYSTEM_LOCKED(HttpStatus.CONFLICT, "This is a system item; its code, category and removal are locked"),
    ENGAGEMENT_PARENT_CLOSED(HttpStatus.CONFLICT, "The record is closed and accepts no new activity"),
    ENGAGEMENT_ASSIGNEE_INVALID(HttpStatus.BAD_REQUEST, "The person is not an active member of this business"),
    ENGAGEMENT_ASSIGNEE_ALREADY_ASSIGNED(HttpStatus.CONFLICT, "The person is already assigned to this record"),
    ENGAGEMENT_LIMIT_REACHED(HttpStatus.CONFLICT, "The record has reached its maximum number of entries"),
    ENGAGEMENT_VERSION_CONFLICT(HttpStatus.CONFLICT, "The entry was changed by someone else, reload it"),
    ENGAGEMENT_FOLLOW_UP_NOT_OPEN(HttpStatus.CONFLICT, "The follow-up is already completed, rescheduled or cancelled"),
    ENGAGEMENT_MASTER_ITEM_INVALID(HttpStatus.BAD_REQUEST, "The chosen list item does not exist or is not active"),
    ENGAGEMENT_CONTACT_INVALID(HttpStatus.BAD_REQUEST, "A chosen contact does not exist in this business"),
    INQUIRY_VERSION_CONFLICT(HttpStatus.CONFLICT, "The inquiry was changed by someone else, reload it"),
    INQUIRY_CLOSED(HttpStatus.CONFLICT, "The inquiry is closed and can no longer be changed"),
    INQUIRY_STATUS_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "This status cannot be chosen by hand"),
    INQUIRY_MASTER_ITEM_INVALID(HttpStatus.BAD_REQUEST, "The chosen list item does not exist or is not active"),
    INQUIRY_BUSINESS_INVALID(HttpStatus.BAD_REQUEST, "The chosen business does not exist or is inactive"),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "Resource not found"),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "Method not allowed"),
    LENGTH_REQUIRED(HttpStatus.LENGTH_REQUIRED, "Content-Length header required"),
    PAYLOAD_TOO_LARGE(HttpStatus.CONTENT_TOO_LARGE, "Request body too large"),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Unsupported media type"),
    TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "Too many requests, try again later"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Unexpected error");

    private final HttpStatus httpStatus;
    private final String title;

    ErrorCode(HttpStatus httpStatus, String title) {
        this.httpStatus = httpStatus;
        this.title = title;
    }

    /**
     * Returns the HTTP status that goes with this code.
     *
     * @return the status
     */
    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    /**
     * Returns the short, generic title (never contains internal details).
     *
     * @return the problem title
     */
    public String getTitle() {
        return title;
    }
}
