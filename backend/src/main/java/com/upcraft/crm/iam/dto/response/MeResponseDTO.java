package com.upcraft.crm.iam.dto.response;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The signed-in user as returned by {@code GET /api/v1/me}.
 *
 * @param userId the account id
 * @param email the account email
 * @param fullName the person's name
 * @param tenant the business the token is bound to, or null when none is chosen yet
 */
public record MeResponseDTO(UUID userId, String email, String fullName,
        @Schema(nullable = true) TenantSummaryResponseDTO tenant) {
}
