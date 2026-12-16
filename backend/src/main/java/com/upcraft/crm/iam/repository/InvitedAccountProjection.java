package com.upcraft.crm.iam.repository;

import java.util.UUID;

/**
 * What {@code create_invited_account} returns: the account of the invited email, whether this call created it, and
 * its status.
 */
public interface InvitedAccountProjection {

    /**
     * Returns the account id.
     *
     * @return the id
     */
    UUID getUserId();

    /**
     * Tells whether this call created the account.
     *
     * @return true for a new account, false when the email already had one
     */
    Boolean getWasCreated();

    /**
     * Returns the account status (INVITED while no password was set, ACTIVE once it was).
     *
     * @return the status text
     */
    String getAccountStatus();
}
