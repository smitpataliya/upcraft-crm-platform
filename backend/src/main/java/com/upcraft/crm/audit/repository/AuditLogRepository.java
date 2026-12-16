package com.upcraft.crm.audit.repository;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Repository;

/**
 * Adds rows to the append-only {@code audit_log} table. There is deliberately no way to read, change or delete a
 * row through this class, and the database role the application runs as has no right to change or delete one
 * either. Must be called inside a transaction bound to the business, so Row-Level Security accepts the row.
 */
@Repository
public class AuditLogRepository {

    private static final String INSERT_AUDIT_ROW_SQL =
            "insert into audit_log (id, tenant_id, actor_user_id, action, entity_type, entity_id, changes, "
                    + "request_id, occurred_at) values (?1, ?2, ?3, ?4, ?5, ?6, cast(?7 as jsonb), ?8, ?9)";

    private final EntityManager entityManager;

    /**
     * Creates the repository.
     *
     * @param entityManager the shared entity manager, bound to the current transaction
     */
    public AuditLogRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /**
     * Inserts one audit row.
     *
     * @param auditRowId the new row id
     * @param tenantId the business the change happened in
     * @param actorUserId who did it, or null for the platform operator or the system
     * @param action the {@code AuditAction} name
     * @param entityType the {@code AuditEntityType} name
     * @param entityId the record changed, or null
     * @param changesJson a JSON object describing the change; never a password, token or personal data
     * @param requestId the trace id of the request, or null
     * @param occurredAt when it happened
     */
    public void insert(UUID auditRowId, UUID tenantId, UUID actorUserId, String action, String entityType,
            UUID entityId, String changesJson, String requestId, Instant occurredAt) {
        entityManager.createNativeQuery(INSERT_AUDIT_ROW_SQL)
                .setParameter(1, auditRowId)
                .setParameter(2, tenantId)
                .setParameter(3, actorUserId)
                .setParameter(4, action)
                .setParameter(5, entityType)
                .setParameter(6, entityId)
                .setParameter(7, changesJson)
                .setParameter(8, requestId)
                .setParameter(9, occurredAt)
                .executeUpdate();
    }
}
