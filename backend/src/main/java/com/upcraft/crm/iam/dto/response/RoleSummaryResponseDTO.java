package com.upcraft.crm.iam.dto.response;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One role in the role list.
 *
 * @param id the role id
 * @param name the role's name
 * @param description the role's description, or null
 * @param system true for the Admin role, which cannot be changed or deleted
 * @param memberCount how many users hold the role (invited, active or disabled)
 * @param version the version to send back when editing the role
 */
public record RoleSummaryResponseDTO(UUID id, String name, @Schema(nullable = true) String description,
        boolean system, long memberCount, long version) {
}
