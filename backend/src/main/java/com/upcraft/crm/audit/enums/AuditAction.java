package com.upcraft.crm.audit.enums;

/**
 * What happened, as stored in {@code audit_log.action}. The constant's name is the stored value, so a
 * recorded history never changes meaning when code is renamed: add constants, never rename them.
 */
public enum AuditAction {
    BUSINESS_PROVISIONED,
    INVITATION_RENEWED,
    INVITATION_ACCEPTED,
    ROLE_CREATED,
    ROLE_CLONED,
    ROLE_UPDATED,
    ROLE_ACCESS_CHANGED,
    ROLE_DELETED
}
