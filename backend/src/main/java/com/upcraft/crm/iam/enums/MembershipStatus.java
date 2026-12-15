package com.upcraft.crm.iam.enums;

/**
 * Business state of a membership (the membership_status column), separate from the row lifecycle
 * status. Only an {@link #ACTIVE} membership lets the user work in the business.
 */
public enum MembershipStatus {

    /** Created by an invitation that has not been accepted yet. */
    INVITED,
    /** The user can sign in to the business. */
    ACTIVE,
    /** Switched off by an administrator; keeps its history. */
    DISABLED
}
