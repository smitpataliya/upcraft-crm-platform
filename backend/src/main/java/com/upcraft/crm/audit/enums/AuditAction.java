package com.upcraft.crm.audit.enums;

import org.springframework.modulith.NamedInterface;

/**
 * What happened, as stored in {@code audit_log.action}. The constant's name is the stored value, so a
 * recorded history never changes meaning when code is renamed: add constants, never rename them.
 */
@NamedInterface("api")
public enum AuditAction {
    BUSINESS_PROVISIONED,
    INVITATION_RENEWED,
    INVITATION_ACCEPTED,
    ROLE_CREATED,
    ROLE_CLONED,
    ROLE_UPDATED,
    ROLE_ACCESS_CHANGED,
    ROLE_DELETED,
    MEMBER_INVITED,
    MEMBER_INVITATION_RESENT,
    MEMBER_INVITATION_REVOKED,
    MEMBER_ROLE_CHANGED,
    MEMBER_DISABLED,
    MEMBER_ENABLED,
    CRM_BUSINESS_CREATED,
    CRM_BUSINESS_UPDATED,
    CRM_BUSINESS_DEACTIVATED,
    CRM_BUSINESS_ACTIVATED,
    CRM_BUSINESS_DELETED,
    CONTACT_CREATED,
    CONTACT_UPDATED,
    CONTACT_DELETED,
    MASTER_ITEM_CREATED,
    MASTER_ITEM_UPDATED,
    MASTER_ITEM_DEACTIVATED,
    MASTER_ITEM_ACTIVATED,
    MASTER_ITEM_DELETED,
    MASTER_ITEMS_REORDERED,
    MASTER_ITEMS_SEEDED,
    INQUIRY_CREATED,
    INQUIRY_UPDATED,
    INQUIRY_STATUS_CHANGED,
    INQUIRY_ASSIGNED,
    INQUIRY_CLOSED
}
