package com.upcraft.crm.iam.repository;

import java.util.UUID;

/**
 * Read-only row returned by the find_active_memberships database function: one business a user
 * can sign in to.
 */
public interface ActiveMembershipProjection {

    /**
     * Returns the business id.
     *
     * @return the tenant id
     */
    UUID getTenantId();

    /**
     * Returns the business display name.
     *
     * @return the tenant name
     */
    String getTenantName();
}
