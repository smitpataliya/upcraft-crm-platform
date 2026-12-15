package com.upcraft.crm.platform.tenancy;

import java.util.UUID;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;

import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Binds the current tenant to the database transaction (layer 2 of ADR-0002, mechanism in ADR-0008).
 * Right after a transaction begins it runs {@code set_config('app.tenant_id', tenant, true)}; the
 * {@code true} makes the setting transaction-local, so it disappears on commit or rollback and can
 * never leak to the next user of a pooled connection. Row-Level Security policies read that setting.
 */
public class TenantAwareJpaTransactionManager extends JpaTransactionManager {

    private static final String BIND_TENANT_SQL = "select set_config('app.tenant_id', ?1, true)";

    /**
     * Creates the transaction manager for the given entity manager factory.
     *
     * @param entityManagerFactory factory whose transactions get the tenant binding
     */
    public TenantAwareJpaTransactionManager(EntityManagerFactory entityManagerFactory) {
        super(entityManagerFactory);
    }

    /**
     * Begins the transaction as usual, then binds the tenant. When no tenant is bound nothing is
     * set, and the database policies return zero rows (fail closed).
     *
     * @param transaction the transaction object created by Spring
     * @param definition the requested transaction attributes
     */
    @Override
    protected void doBegin(Object transaction, TransactionDefinition definition) {
        super.doBegin(transaction, definition);
        TenantContextHolder.findCurrentTenantIdentifier()
                .ifPresent(tenantIdentifier -> bindTenantOrAbort(transaction, tenantIdentifier));
    }

    /**
     * Runs the set_config statement inside the transaction that just began. If it fails the
     * half-started transaction is rolled back and cleaned up so no connection stays bound.
     */
    private void bindTenantOrAbort(Object transaction, UUID tenantIdentifier) {
        EntityManagerHolder entityManagerHolder =
                (EntityManagerHolder) TransactionSynchronizationManager.getResource(obtainEntityManagerFactory());
        EntityManager entityManager = entityManagerHolder.getEntityManager();
        try {
            entityManager.createNativeQuery(BIND_TENANT_SQL)
                    .setParameter(1, tenantIdentifier.toString())
                    .getSingleResult();
        } catch (RuntimeException bindingFailure) {
            try {
                entityManager.getTransaction().rollback();
            } finally {
                doCleanupAfterCompletion(transaction);
            }
            throw bindingFailure;
        }
    }
}
