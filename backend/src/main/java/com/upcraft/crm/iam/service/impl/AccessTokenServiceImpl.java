package com.upcraft.crm.iam.service.impl;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.upcraft.crm.iam.config.CrmSecurityProperties;
import com.upcraft.crm.iam.model.IssuedAccessToken;
import com.upcraft.crm.iam.security.AccessTokenClaims;
import com.upcraft.crm.iam.service.AccessTokenService;

/**
 * Signs HS256 access tokens with the issuer, audience and lifetime from the configuration.
 */
@Service
@RequiredArgsConstructor
public class AccessTokenServiceImpl implements AccessTokenService {

    private final JwtEncoder jwtEncoder;
    private final CrmSecurityProperties crmSecurityProperties;
    private final Clock applicationClock;

    /**
     * {@inheritDoc}
     */
    @Override
    public IssuedAccessToken issueAccessToken(UUID userId, UUID tenantId, UUID sessionId) {
        Instant issuedAt = applicationClock.instant();
        Instant expiresAt = issuedAt.plus(crmSecurityProperties.accessTokenTtl());
        JwtClaimsSet.Builder claimsBuilder = JwtClaimsSet.builder()
                .issuer(crmSecurityProperties.jwtIssuer())
                .audience(List.of(crmSecurityProperties.jwtAudience()))
                .subject(userId.toString())
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .claim(AccessTokenClaims.SESSION_ID, sessionId.toString());
        if (tenantId != null) {
            claimsBuilder.claim(AccessTokenClaims.TENANT_ID, tenantId.toString());
        }
        JwsHeader jwsHeader = JwsHeader.with(MacAlgorithm.HS256).build();
        String tokenValue = jwtEncoder.encode(JwtEncoderParameters.from(jwsHeader, claimsBuilder.build()))
                .getTokenValue();
        return new IssuedAccessToken(tokenValue, crmSecurityProperties.accessTokenTtl().toSeconds());
    }
}
