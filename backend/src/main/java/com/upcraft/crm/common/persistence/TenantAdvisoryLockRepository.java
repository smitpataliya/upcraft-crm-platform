package com.upcraft.crm.common.persistence;

import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Repository;

/**
 * Takes a PostgreSQL advisory lock that lasts until the end of the current transaction, so that two requests of one
 * workspace which first count rows and then insert one (the per-workspace limits) take turns instead of both seeing
 * the same count. The lock belongs to one workspace and one purpose, so other workspaces are never held up. Must be
 * called inside a write transaction.
 */
@Repository
public class TenantAdvisoryLockRepository {

    private static final String ACQUIRE_LOCK_SQL =
            "select count(*) from (select pg_advisory_xact_lock(hashtextextended(cast(?1 as text), 0))) as acquired";
    private static final String LOCK_NAME_SEPARATOR = ":";

    private final EntityManager entityManager;

    /**
     * Creates the repository.
     *
     * @param entityManager the shared entity manager, bound to the current transaction
     */
    public TenantAdvisoryLockRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /**
     * Waits for and takes the lock of one purpose in one workspace; it is released when the transaction ends.
     * The wait is short because the holder only counts and inserts one row.
     *
     * @param purpose what the lock protects, for example {@code crm.business.limit}
     * @param tenantId the workspace
     */
    public void acquireUntilTransactionEnds(String purpose, UUID tenantId) {
        entityManager.createNativeQuery(ACQUIRE_LOCK_SQL)
                .setParameter(1, purpose + LOCK_NAME_SEPARATOR + tenantId)
                .getSingleResult();
    }
}
