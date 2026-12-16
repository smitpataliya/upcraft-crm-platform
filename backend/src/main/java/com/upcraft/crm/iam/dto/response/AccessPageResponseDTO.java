package com.upcraft.crm.iam.dto.response;

/**
 * One page of the registry, for the rows of the matrix editor.
 *
 * @param code the page code to use in matrix requests
 * @param group the section the page is listed under
 * @param name the name shown in the menu and the matrix
 * @param description a short explanation
 * @param adminOnly true when only the Admin role may hold access to the page (it cannot be granted to others)
 */
public record AccessPageResponseDTO(String code, String group, String name, String description, boolean adminOnly) {
}
