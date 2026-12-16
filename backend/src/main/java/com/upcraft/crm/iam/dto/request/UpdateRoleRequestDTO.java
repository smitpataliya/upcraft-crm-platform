package com.upcraft.crm.iam.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code PATCH /api/v1/roles/{id}}: rename a role or change its description.
 *
 * @param name the new name, unique in the business ignoring letter case
 * @param description the new description, or empty
 * @param version the role version the editor loaded; a different current version means someone else changed
 *         the role in between and the change is refused with 409
 */
public record UpdateRoleRequestDTO(
        @NotBlank(message = "Role name is required")
        @Size(max = 100, message = "Role name must be at most 100 characters")
        String name,

        @Size(max = 500, message = "Description must be at most 500 characters")
        String description,

        @NotNull(message = "Version is required")
        Long version) {
}
