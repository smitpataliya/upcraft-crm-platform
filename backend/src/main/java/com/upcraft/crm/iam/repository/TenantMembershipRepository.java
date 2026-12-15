package com.upcraft.crm.iam.repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.upcraft.crm.iam.entity.TenantMembershipEntity;
import com.upcraft.crm.iam.enums.MembershipStatus;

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

    /**
     * Lists the memberships of the current business that hold a system role (Admin) and have not accepted
     * their invitation yet. Limited to the business bound to the transaction.
     *
     * @param invitedStatus the INVITED status
     * @return the waiting Admin memberships, usually one
     */
    @Query("select membership from TenantMembershipEntity membership "
            + "where membership.membershipStatus = :invitedStatus "
            + "and membership.roleId in (select role.id from RoleEntity role where role.systemRole = true)")
    List<TenantMembershipEntity> findPendingAdminMemberships(@Param("invitedStatus") MembershipStatus invitedStatus);

    /**
     * Turns an INVITED membership into an ACTIVE one. A single UPDATE; it changes nothing when the
     * membership is no longer INVITED.
     *
     * @param membershipId the membership to activate
     * @param invitedStatus the INVITED status the row must still have
     * @param activeStatus the ACTIVE status to set
     * @param now the update time
     * @return 1 when the membership was activated, 0 otherwise
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update TenantMembershipEntity membership set membership.membershipStatus = :activeStatus, "
            + "membership.updatedAt = :now where membership.id = :membershipId "
            + "and membership.membershipStatus = :invitedStatus")
    int activateInvitedMembership(@Param("membershipId") UUID membershipId,
            @Param("invitedStatus") MembershipStatus invitedStatus,
            @Param("activeStatus") MembershipStatus activeStatus, @Param("now") Instant now);
}
