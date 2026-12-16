package com.upcraft.crm.audit.enums;

/**
 * The kind of record an audit entry is about, as stored in {@code audit_log.entity_type}.
 */
public enum AuditEntityType {
    TENANT,
    INVITATION,
    ROLE,
    MEMBERSHIP,
    CRM_BUSINESS,
    CONTACT
}
