package com.upcraft.crm.iam.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.upcraft.crm.iam.entity.TenantMembershipEntity;

/**
 * Access to memberships. Before a business is chosen (login, refresh) the only way in is the
 * database function, which lists one user's active businesses and nothing else.
 */
public interface TenantMembershipRepository extends JpaRepository<TenantMembershipEntity, UUID> {

    /**
     * Lists the active businesses of one user. Used by login, refresh and select-tenant, which run
     * before any tenant is bound to the transaction. Read-only; calls find_active_memberships.
     *
     * @param userId the user whose businesses are listed
     * @return the businesses ordered by name, empty when the user has none
     */
    @Query(value = "select tenant_id as \"tenantId\", tenant_name as \"tenantName\" "
            + "from find_active_memberships(:userId)", nativeQuery = true)
    List<ActiveMembershipProjection> findActiveMemberships(@Param("userId") UUID userId);
}
