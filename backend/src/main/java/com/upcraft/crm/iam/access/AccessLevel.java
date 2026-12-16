package com.upcraft.crm.iam.access;

/**
 * What an endpoint needs on its page (doc 10 rules 5 to 7). WRITE covers create, edit, status change,
 * assign, complete and soft delete; it always implies READ.
 */
public enum AccessLevel {
    READ,
    WRITE
}
