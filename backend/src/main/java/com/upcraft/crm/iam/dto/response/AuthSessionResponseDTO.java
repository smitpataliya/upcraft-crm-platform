package com.upcraft.crm.iam.dto.response;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Result of login, refresh and select-tenant. The refresh token is not in the body; it travels in
 * an HttpOnly cookie. Its text form hides the access token so it cannot reach a log.
 *
 * @param accessToken the signed access token to send as a Bearer header
 * @param tokenType always "Bearer"
 * @param expiresInSeconds seconds until the access token expires
 * @param tenant the business the token is bound to, or null while a choice is still needed
 * @param tenants every business the user can choose from
 * @param tenantSelectionRequired true when the user has several businesses and has not chosen one
 */
public record AuthSessionResponseDTO(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        @Schema(nullable = true) TenantSummaryResponseDTO tenant,
        List<TenantSummaryResponseDTO> tenants,
        boolean tenantSelectionRequired) {

    /**
     * Hides the access token from log output.
     *
     * @return a text form without the token
     */
    @Override
    public String toString() {
        return "AuthSessionResponseDTO[accessToken=***, tenant=" + tenant + "]";
    }
}
