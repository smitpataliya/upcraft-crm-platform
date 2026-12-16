package com.upcraft.crm.iam.repository;

import java.util.UUID;

/**
 * Read-only row of the "members per role" query: how many memberships hold each role.
 */
public interface RoleMemberCountProjection {

    /**
     * Returns the role.
     *
     * @return the role id
     */
    UUID getRoleId();

    /**
     * Returns how many memberships (invited, active or disabled) hold the role.
     *
     * @return the member count
     */
    long getMemberCount();
}
