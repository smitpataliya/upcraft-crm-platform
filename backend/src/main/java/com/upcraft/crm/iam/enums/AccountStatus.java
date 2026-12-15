package com.upcraft.crm.iam.enums;

/**
 * Business state of a login account (the account_status column), separate from the row lifecycle
 * status. Only an {@link #ACTIVE} account can log in.
 */
public enum AccountStatus {

    /** Created by an invitation, password not set yet. */
    INVITED,
    /** Can log in. */
    ACTIVE,
    /** Locked by an administrator or security action. */
    LOCKED,
    /** Switched off; keeps its history but can never log in. */
    DISABLED
}
