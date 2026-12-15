package com.upcraft.crm.iam.repository;

import java.util.UUID;

/**
 * Read-only row returned by the find_invitation_for_acceptance database function: the ids needed to
 * accept one invitation (nothing about the person or the token).
 */
public interface UsableInvitationProjection {

    /**
     * Returns the invitation id.
     *
     * @return the invitation id
     */
    UUID getInvitationId();

    /**
     * Returns the business the invitation belongs to.
     *
     * @return the tenant id
     */
    UUID getTenantId();

    /**
     * Returns the membership the invitation activates.
     *
     * @return the membership id
     */
    UUID getMembershipId();

    /**
     * Returns the account the invitation was created for.
     *
     * @return the user id
     */
    UUID getUserId();
}
