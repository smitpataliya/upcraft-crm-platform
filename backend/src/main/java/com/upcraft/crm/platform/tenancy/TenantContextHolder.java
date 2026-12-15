package com.upcraft.crm.platform.tenancy;

import java.util.Optional;
import java.util.UUID;

/**
 * Holds the tenant of the unit of work running on the current thread. The web filter sets it from
 * the access token; background tasks set it from an explicit parameter through
 * {@link TenantTaskRunner}. It is read when a transaction begins and when Hibernate opens a session.
 */
public final class TenantContextHolder {

    private static final ThreadLocal<UUID> CURRENT_TENANT_IDENTIFIER = new ThreadLocal<>();

    private TenantContextHolder() {
    }

    /**
     * Returns the tenant bound to this thread, if any.
     *
     * @return the tenant identifier, or empty when no tenant is bound (the database then returns zero rows)
     */
    public static Optional<UUID> findCurrentTenantIdentifier() {
        return Optional.ofNullable(CURRENT_TENANT_IDENTIFIER.get());
    }

    /**
     * Binds a tenant to this thread. Callers must clear it again; prefer {@link TenantScope}.
     *
     * @param tenantIdentifier the tenant that the current unit of work belongs to
     */
    public static void setCurrentTenantIdentifier(UUID tenantIdentifier) {
        CURRENT_TENANT_IDENTIFIER.set(tenantIdentifier);
    }

    /**
     * Removes the tenant from this thread so a pooled thread cannot carry it into the next task.
     */
    public static void clear() {
        CURRENT_TENANT_IDENTIFIER.remove();
    }
}
