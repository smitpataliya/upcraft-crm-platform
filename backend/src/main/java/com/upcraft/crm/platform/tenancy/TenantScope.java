package com.upcraft.crm.platform.tenancy;

import java.util.UUID;

/**
 * Binds a tenant to the current thread for the length of a try-with-resources block and restores
 * whatever was bound before, so scopes can nest and a thread never keeps a stale tenant.
 */
public final class TenantScope implements AutoCloseable {

    private final UUID previousTenantIdentifier;

    private TenantScope(UUID previousTenantIdentifier) {
        this.previousTenantIdentifier = previousTenantIdentifier;
    }

    /**
     * Opens a scope for the given tenant.
     *
     * @param tenantIdentifier tenant to bind to the current thread
     * @return a scope that restores the previous binding when closed
     */
    public static TenantScope open(UUID tenantIdentifier) {
        UUID previousTenantIdentifier = TenantContextHolder.findCurrentTenantIdentifier().orElse(null);
        TenantContextHolder.setCurrentTenantIdentifier(tenantIdentifier);
        return new TenantScope(previousTenantIdentifier);
    }

    /**
     * Restores the tenant that was bound before this scope was opened, or clears the thread.
     */
    @Override
    public void close() {
        if (previousTenantIdentifier == null) {
            TenantContextHolder.clear();
            return;
        }
        TenantContextHolder.setCurrentTenantIdentifier(previousTenantIdentifier);
    }
}
