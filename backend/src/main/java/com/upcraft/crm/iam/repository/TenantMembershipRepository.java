package com.upcraft.crm.iam.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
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
     * Finds the role an account holds in the current business, when the membership is active.
     *
     * @param userId the account
     * @param activeStatus the ACTIVE status
     * @return the role id, or empty when the account is not an active member of the current business
     */
    @Query("select membership.roleId from TenantMembershipEntity membership "
            + "where membership.userId = :userId and membership.membershipStatus = :activeStatus")
    Optional<UUID> findRoleIdOfActiveMember(@Param("userId") UUID userId,
            @Param("activeStatus") MembershipStatus activeStatus);

    /**
     * Tells whether any membership (invited, active or disabled) of the current business holds the role.
     *
     * @param roleId the role
     * @return true when at least one membership holds it
     */
    boolean existsByRoleId(UUID roleId);

    /**
     * Counts the memberships per role in the current business, for the role list.
     *
     * @return one row per role that is held by at least one membership
     */
    @Query("select membership.roleId as roleId, count(membership) as memberCount "
            + "from TenantMembershipEntity membership group by membership.roleId")
    List<RoleMemberCountProjection> countMembersPerRole();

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
