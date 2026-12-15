package com.upcraft.crm.iam.config;

import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * Creates the access-token signer and checker. Tokens are signed with HS256 using the secret from
 * the environment. The checker verifies the signature, the expiry, the issuer and the audience on
 * every request (spring-security rule, section 5).
 */
@Configuration
public class JwtConfig {

    private static final String HMAC_ALGORITHM_NAME = "HmacSHA256";

    /**
     * Builds the signing key from the configured secret.
     *
     * @param crmSecurityProperties holds the secret
     * @return the HMAC key shared by the encoder and the decoder
     */
    @Bean
    public SecretKey accessTokenSigningKey(CrmSecurityProperties crmSecurityProperties) {
        return new SecretKeySpec(
                crmSecurityProperties.jwtSecret().getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM_NAME);
    }

    /**
     * Creates the encoder that signs new access tokens.
     *
     * @param accessTokenSigningKey the HMAC key
     * @return the JWT encoder
     */
    @Bean
    public JwtEncoder jwtEncoder(SecretKey accessTokenSigningKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(accessTokenSigningKey));
    }

    /**
     * Creates the decoder that verifies incoming access tokens (signature, expiry, issuer, audience).
     *
     * @param accessTokenSigningKey the HMAC key
     * @param crmSecurityProperties holds the expected issuer and audience
     * @return the JWT decoder
     */
    @Bean
    public JwtDecoder jwtDecoder(SecretKey accessTokenSigningKey, CrmSecurityProperties crmSecurityProperties) {
        NimbusJwtDecoder jwtDecoder = NimbusJwtDecoder.withSecretKey(accessTokenSigningKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
        OAuth2TokenValidator<Jwt> audienceValidator = jwt -> jwt.getAudience() != null
                && jwt.getAudience().contains(crmSecurityProperties.jwtAudience())
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Wrong audience", null));
        jwtDecoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(List.of(
                JwtValidators.createDefaultWithIssuer(crmSecurityProperties.jwtIssuer()),
                audienceValidator)));
        return jwtDecoder;
    }
}
