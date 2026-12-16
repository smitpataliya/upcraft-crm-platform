package com.upcraft.crm.iam.dto.request;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code PUT /api/v1/roles/{id}/access}: the whole matrix of the role. A page that is not listed
 * becomes "no access".
 *
 * @param version the role version the editor loaded; a different current version means someone else changed
 *         the role in between and the change is refused with 409
 * @param pages the rows of the matrix, at most one per page
 */
public record UpdateRoleAccessRequestDTO(
        @NotNull(message = "Version is required")
        Long version,

        @NotNull(message = "Pages are required")
        @Size(max = 100, message = "Too many pages")
        List<@Valid PageAccessRequestDTO> pages) {
}
