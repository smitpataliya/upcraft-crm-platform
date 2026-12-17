package com.upcraft.crm.iam.service;

import java.util.UUID;

import org.springframework.modulith.NamedInterface;

/**
 * What other modules (engagement now; leads, deals and tickets later) may ask about the members of the current
 * business without knowing how memberships are stored. Every method must run inside a transaction of the current
 * workspace, so a member of another workspace is never found.
 */
@NamedInterface("api")
public interface MemberReferenceService {

    /**
     * Tells whether an account is an active member of the current workspace (not invited only, not disabled).
     *
     * @param userId the account
     * @return true when the account holds an active membership here
     */
    boolean isActiveMember(UUID userId);
}
