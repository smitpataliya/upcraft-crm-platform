package com.upcraft.crm.iam.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.upcraft.crm.iam.entity.InvitationEntity;

/**
 * Access to invitations. Before a business is bound (the buyer opens the link) the only way in is the
 * database function, which returns the one usable invitation for a token hash and nothing else.
 */
public interface InvitationRepository extends JpaRepository<InvitationEntity, UUID> {

    /**
     * Finds the invitation for a token hash if it is unused, not revoked and not expired. Runs before any
     * tenant is bound to the transaction; calls find_invitation_for_acceptance.
     *
     * @param tokenHash the SHA-256 hash (hex) of the token from the link
     * @return the invitation ids, or empty when the token is unknown or unusable
     */
    @Query(value = "select invitation_id as \"invitationId\", tenant_id as \"tenantId\", "
            + "membership_id as \"membershipId\", user_id as \"userId\" "
            + "from find_invitation_for_acceptance(:tokenHash)", nativeQuery = true)
    Optional<UsableInvitationProjection> findUsableByTokenHash(@Param("tokenHash") String tokenHash);

    /**
     * Revokes every invitation of a membership that is still open (not used, not revoked), so an old link
     * stops working when a new one is issued. Limited to the business bound to the transaction.
     *
     * @param membershipId the membership whose open invitations are revoked
     * @param now the current time
     * @return how many invitations were revoked
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update InvitationEntity invitation set invitation.revokedAt = :now, invitation.updatedAt = :now "
            + "where invitation.membershipId = :membershipId and invitation.acceptedAt is null "
            + "and invitation.revokedAt is null")
    int revokeOpenInvitations(@Param("membershipId") UUID membershipId, @Param("now") Instant now);

    /**
     * Marks an invitation used. One UPDATE decides the winner when two requests arrive together: only the
     * request that changes the row gets 1 back.
     *
     * @param invitationId the invitation to use
     * @param now the current time
     * @return 1 when this call used the invitation, 0 when it was already used, revoked or expired
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update InvitationEntity invitation set invitation.acceptedAt = :now, invitation.updatedAt = :now "
            + "where invitation.id = :invitationId and invitation.acceptedAt is null "
            + "and invitation.revokedAt is null and invitation.expiresAt > :now")
    int markAccepted(@Param("invitationId") UUID invitationId, @Param("now") Instant now);

    /**
     * Counts the invitations the current business created since a point in time (the daily invitation limit).
     *
     * @param since the start of the window
     * @return how many invitations were created in it
     */
    long countByCreatedAtAfter(Instant since);

    /**
     * Tells whether any invitation of the membership was accepted, i.e. the person once joined.
     *
     * @param membershipId the membership
     * @return true when an accepted invitation exists
     */
    boolean existsByMembershipIdAndAcceptedAtIsNotNull(UUID membershipId);

    /**
     * Finds when the newest invitation of a membership was created (the resend cooldown).
     *
     * @param membershipId the membership
     * @return the time, or empty when the membership has no invitation
     */
    @Query("select max(invitation.createdAt) from InvitationEntity invitation "
            + "where invitation.membershipId = :membershipId")
    Optional<Instant> findLatestCreatedAt(@Param("membershipId") UUID membershipId);
}
