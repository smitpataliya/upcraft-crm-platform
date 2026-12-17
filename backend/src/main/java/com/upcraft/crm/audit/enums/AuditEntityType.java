package com.upcraft.crm.audit.enums;

import org.springframework.modulith.NamedInterface;

/**
 * The kind of record an audit entry is about, as stored in {@code audit_log.entity_type}.
 */
@NamedInterface("api")
public enum AuditEntityType {
    TENANT,
    INVITATION,
    ROLE,
    MEMBERSHIP,
    CRM_BUSINESS,
    CONTACT,
    MASTER_ITEM,
    INQUIRY
}
