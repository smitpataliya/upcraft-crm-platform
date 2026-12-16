package com.upcraft.crm.iam.repository;

import java.time.Instant;
import java.util.UUID;

import com.upcraft.crm.iam.enums.MembershipStatus;

/**
 * One row of the member list: a membership with the account's email and name, the role's name, the end of its
 * open invitation (if any) and how many of its invitations were accepted. Never carries a password hash or a token.
 */
public interface MemberRowProjection {

    /**
     * Returns the membership id.
     *
     * @return the id
     */
    UUID getId();

    /**
     * Returns the account email.
     *
     * @return the email
     */
    String getEmail();

    /**
     * Returns the account's full name.
     *
     * @return the name
     */
    String getFullName();

    /**
     * Returns the id of the member's role.
     *
     * @return the role id
     */
    UUID getRoleId();

    /**
     * Returns the name of the member's role.
     *
     * @return the role name
     */
    String getRoleName();

    /**
     * Returns the membership status.
     *
     * @return INVITED, ACTIVE or DISABLED
     */
    MembershipStatus getMembershipStatus();

    /**
     * Returns when the member last signed in to this business.
     *
     * @return the time, or null
     */
    Instant getLastLoginAt();

    /**
     * Returns the membership row version, used for edit conflicts.
     *
     * @return the version
     */
    long getVersion();

    /**
     * Returns when the open invitation ends.
     *
     * @return the time, or null when no invitation is open
     */
    Instant getInvitationExpiresAt();

    /**
     * Returns how many invitations of this membership were accepted.
     *
     * @return the count
     */
    Long getAcceptedInvitationCount();
}
