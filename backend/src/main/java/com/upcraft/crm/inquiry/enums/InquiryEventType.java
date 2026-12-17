package com.upcraft.crm.inquiry.enums;

/**
 * The codes of the history lines the inquiry module writes on its own timeline (the engagement engine writes the
 * lines for notes, assignees, follow-ups and conversations). A code matches {@code ^[A-Z][A-Z0-9_]*$}, the shape the
 * history table accepts.
 */
public enum InquiryEventType {
    INQUIRY_CREATED,
    INQUIRY_STATUS_CHANGED,
    INQUIRY_BUSINESS_LINKED,
    INQUIRY_BUSINESS_UNLINKED,
    INQUIRY_CLOSED
}
