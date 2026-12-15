package com.upcraft.crm.platform.tenancy;

import java.util.UUID;

import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.stereotype.Component;

/**
 * Tells Hibernate which tenant the current session belongs to, so every query on an entity with
 * {@code @TenantId} gets a tenant predicate and every insert is stamped automatically (layer 1 of
 * ADR-0002). When no tenant is bound it returns a "no tenant" sentinel that belongs to no business,
 * so the result is empty and inserts are rejected (fail closed). It cannot throw instead, because
 * Spring Data JPA opens a session at startup to validate query methods, before any tenant exists
 * (found by the spike on 14-12-2026, see ADR-0008).
 */
@Component
public class TenantIdentifierResolver implements CurrentTenantIdentifierResolver<UUID> {

    /** Matches no tenant row: the foreign key blocks inserts and no query finds a row. */
    public static final UUID NO_TENANT_IDENTIFIER = new UUID(0L, 0L);

    /**
     * Returns the tenant bound to the current thread, or the no-tenant sentinel.
     *
     * @return the tenant identifier, never null
     */
    @Override
    public UUID resolveCurrentTenantIdentifier() {
        return TenantContextHolder.findCurrentTenantIdentifier().orElse(NO_TENANT_IDENTIFIER);
    }

    /**
     * Existing sessions must belong to the current tenant, so a session opened for one tenant is
     * never reused for another.
     *
     * @return always true
     */
    @Override
    public boolean validateExistingCurrentSessions() {
        return true;
    }
}
