package com.upcraft.crm.iam.security;

import java.util.Optional;
import java.util.UUID;

import org.springframework.modulith.NamedInterface;

/**
 * The caller of the current request, read once from the verified access token so business code
 * never parses token claims itself.
 *
 * @param userId the account id (the token subject)
 * @param tenantId the business the token is bound to, or null when none is chosen yet
 * @param sessionId the login session the token belongs to
 */
@NamedInterface("api")
public record AuthenticatedUser(UUID userId, UUID tenantId, UUID sessionId) {

    /**
     * Returns the business of the token, if one is chosen.
     *
     * @return the tenant id, or empty
     */
    public Optional<UUID> findTenantId() {
        return Optional.ofNullable(tenantId);
    }
}
