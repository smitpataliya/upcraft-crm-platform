package com.upcraft.crm.iam.access;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

/**
 * What one member of one business may do: the role they hold in it and the right on every page. The system
 * ADMIN role holds every page, including pages added later, so it needs no stored matrix.
 *
 * @param roleId the member's role
 * @param roleName the role's name
 * @param systemRole true for the ADMIN role
 * @param accessVersion the role's access version when this was read
 * @param permissions the right on every page; a page missing from the map means no access
 */
public record CallerAccess(UUID roleId, String roleName, boolean systemRole, long accessVersion,
        Map<PageCode, PagePermission> permissions) {

    /**
     * Copies the permissions so the record cannot be changed after it is cached.
     */
    public CallerAccess {
        permissions = permissions.isEmpty() ? Map.of() : Map.copyOf(new EnumMap<>(permissions));
    }

    /**
     * Returns the right on one page.
     *
     * @param pageCode the page
     * @return the right; none when the role holds nothing on the page
     */
    public PagePermission permissionFor(PageCode pageCode) {
        if (systemRole) {
            return PagePermission.FULL;
        }
        return permissions.getOrDefault(pageCode, PagePermission.NONE);
    }

    /**
     * Tells whether the member may do what an endpoint needs.
     *
     * @param pageCode the endpoint's page
     * @param accessLevel the level the endpoint needs
     * @return true when allowed
     */
    public boolean allows(PageCode pageCode, AccessLevel accessLevel) {
        return permissionFor(pageCode).allows(accessLevel);
    }
}
