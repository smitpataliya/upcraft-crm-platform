package com.upcraft.crm.iam.enums;

/**
 * Roles the platform creates itself in every business. They cannot be edited or deleted by the business
 * (docs/10-roles-and-access.md rule 2). Only ADMIN exists today.
 */
public enum SystemRole {

    /** Full access to every page, including pages added later. The buyer of a business holds it. */
    ADMIN("ADMIN", "Full access to every page. Created with the business and cannot be changed.");

    private final String roleName;
    private final String roleDescription;

    SystemRole(String roleName, String roleDescription) {
        this.roleName = roleName;
        this.roleDescription = roleDescription;
    }

    /**
     * Returns the name stored in the role table.
     *
     * @return the role name
     */
    public String getRoleName() {
        return roleName;
    }

    /**
     * Returns the description stored in the role table.
     *
     * @return the role description
     */
    public String getRoleDescription() {
        return roleDescription;
    }
}
