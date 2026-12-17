package com.upcraft.crm.audit.service;

import java.util.Map;
import java.util.UUID;

import org.springframework.modulith.NamedInterface;

import com.upcraft.crm.audit.enums.AuditAction;
import com.upcraft.crm.audit.enums.AuditEntityType;

/**
 * Writes the append-only audit log (doc 10 rule 11): who changed which role, matrix, membership or invitation,
 * and what changed. Each entry is written in the same transaction as the change, so a change without its entry
 * (or an entry without its change) cannot exist.
 */
@NamedInterface("api")
public interface AuditLogService {

    /**
     * Records one change.
     *
     * @param tenantId the business the change happened in; the current transaction must be bound to it
     * @param actorUserId who made the change, or null for the platform operator or the system
     * @param auditAction what happened
     * @param auditEntityType the kind of record it happened to
     * @param entityId the record, or null
     * @param changes what changed, as plain values (page codes, levels, names, ids); never a password, token or
     *         personal data such as an email address
     */
    void record(UUID tenantId, UUID actorUserId, AuditAction auditAction, AuditEntityType auditEntityType,
            UUID entityId, Map<String, Object> changes);
}
