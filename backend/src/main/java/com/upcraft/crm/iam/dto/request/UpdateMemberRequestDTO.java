package com.upcraft.crm.iam.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

import com.upcraft.crm.iam.enums.MembershipStatus;

/**
 * Body of {@code PATCH /api/v1/members/{id}}: a new role and / or a new status, with the version the list showed.
 *
 * @param roleId the new role, or null to keep the current one
 * @param status ACTIVE (enable) or DISABLED (disable), or null to keep the current status; INVITED is refused
 * @param version the member's version from the list; a different current version answers 409
 */
public record UpdateMemberRequestDTO(
        UUID roleId,
        MembershipStatus status,
        @NotNull(message = "Version is required")
        Long version) {
}
