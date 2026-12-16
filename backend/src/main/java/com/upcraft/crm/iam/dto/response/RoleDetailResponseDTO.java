package com.upcraft.crm.iam.dto.response;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One role with its whole matrix, as the role editor needs it. Every page of the registry is listed, with
 * no access where the role holds nothing; the Admin role is listed with read and write on every page.
 *
 * @param id the role id
 * @param name the role's name
 * @param description the role's description, or null
 * @param system true for the Admin role, which cannot be changed or deleted
 * @param memberCount how many users hold the role (invited, active or disabled)
 * @param version the version to send back when editing the role or its matrix
 * @param pages one row per page, in menu order
 */
public record RoleDetailResponseDTO(UUID id, String name, @Schema(nullable = true) String description,
        boolean system, long memberCount, long version, List<PageAccessResponseDTO> pages) {
}
