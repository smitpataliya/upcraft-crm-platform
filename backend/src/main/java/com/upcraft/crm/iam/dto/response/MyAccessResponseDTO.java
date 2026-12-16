package com.upcraft.crm.iam.dto.response;

import java.util.Map;
import java.util.UUID;

/**
 * What the signed-in member may do in the business (doc 10 section 5): the menu, routes and buttons of the front
 * end read it. The front end only hides what the API would refuse; the API stays the authority.
 *
 * @param role the member's role in this business
 * @param pages the right on every page, keyed by page code
 */
public record MyAccessResponseDTO(RoleReference role, Map<String, Permission> pages) {

    /**
     * The member's role.
     *
     * @param id the role id
     * @param name the role's name
     * @param system true for the Admin role
     */
    public record RoleReference(UUID id, String name, boolean system) {
    }

    /**
     * The right on one page.
     *
     * @param read the page and its data are visible
     * @param write create, edit and soft delete are allowed
     */
    public record Permission(boolean read, boolean write) {
    }
}
