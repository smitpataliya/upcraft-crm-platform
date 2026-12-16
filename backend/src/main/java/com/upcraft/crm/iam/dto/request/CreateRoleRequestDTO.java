package com.upcraft.crm.iam.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/roles} (a new role with an empty matrix) and of
 * {@code POST /api/v1/roles/{id}/clone} (a new role with a copy of another role's matrix).
 *
 * @param name the role's name, unique in the business ignoring letter case
 * @param description optional explanation shown in the role list
 */
public record CreateRoleRequestDTO(
        @NotBlank(message = "Role name is required")
        @Size(max = 100, message = "Role name must be at most 100 characters")
        String name,

        @Size(max = 500, message = "Description must be at most 500 characters")
        String description) {
}
