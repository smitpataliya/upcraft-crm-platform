package com.upcraft.crm.iam.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

/**
 * Body of {@code POST /api/v1/auth/select-tenant}.
 *
 * @param tenantId the business the user wants to work in
 */
public record SelectTenantRequestDTO(@NotNull(message = "Business is required") UUID tenantId) {
}
