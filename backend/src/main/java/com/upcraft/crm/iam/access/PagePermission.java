package com.upcraft.crm.iam.access;

/**
 * What a role may do on one page.
 *
 * @param canRead the page and its data are visible
 * @param canWrite create, edit, status change and soft delete are allowed; implies {@code canRead}
 */
public record PagePermission(boolean canRead, boolean canWrite) {

    public static final PagePermission NONE = new PagePermission(false, false);
    public static final PagePermission FULL = new PagePermission(true, true);

    /**
     * Tells whether this permission covers the level an endpoint needs.
     *
     * @param accessLevel READ or WRITE
     * @return true when the level is allowed
     */
    public boolean allows(AccessLevel accessLevel) {
        return accessLevel == AccessLevel.READ ? canRead : canWrite;
    }
}
