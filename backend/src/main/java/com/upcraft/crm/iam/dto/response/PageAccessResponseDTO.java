package com.upcraft.crm.iam.dto.response;

/**
 * One row of a role's matrix: what the role may do on one page.
 *
 * @param pageCode the page
 * @param read whether the role may see the page and its data
 * @param write whether the role may create, edit and soft delete on the page
 */
public record PageAccessResponseDTO(String pageCode, boolean read, boolean write) {
}
