package com.upcraft.crm.iam.security;

import java.util.UUID;

import org.springframework.modulith.NamedInterface;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.UnauthorizedException;

/**
 * The single place that reads identity claims out of the verified access token of the current request.
 */
@Component
@NamedInterface("api")
public class CurrentUserResolver {

    /**
     * Returns the caller of the current request.
     *
     * @return the user id and the chosen business (if any)
     * @throws UnauthorizedException when the request carries no valid access token
     */
    public AuthenticatedUser requireCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuthenticationToken)) {
            throw new UnauthorizedException(ErrorCode.UNAUTHENTICATED, "No access token in the security context");
        }
        return fromJwt(jwtAuthenticationToken.getToken());
    }

    /**
     * Reads the user id and the business out of a verified token.
     *
     * @param jwt a token that already passed signature, expiry, issuer and audience checks
     * @return the caller
     * @throws UnauthorizedException when a claim is not a valid id
     */
    public AuthenticatedUser fromJwt(Jwt jwt) {
        try {
            String tenantClaim = jwt.getClaimAsString(AccessTokenClaims.TENANT_ID);
            UUID tenantId = tenantClaim == null ? null : UUID.fromString(tenantClaim);
            String sessionClaim = jwt.getClaimAsString(AccessTokenClaims.SESSION_ID);
            if (sessionClaim == null) {
                throw new UnauthorizedException(ErrorCode.UNAUTHENTICATED, "Access token has no session claim");
            }
            return new AuthenticatedUser(UUID.fromString(jwt.getSubject()), tenantId, UUID.fromString(sessionClaim));
        } catch (IllegalArgumentException malformedClaim) {
            throw new UnauthorizedException(ErrorCode.UNAUTHENTICATED, "Access token has a malformed id claim");
        }
    }
}
