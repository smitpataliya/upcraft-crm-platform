package com.upcraft.crm.iam.config;

import java.util.HashMap;
import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Password hashing as decided in ADR-0009: new hashes use Argon2id, hashes with the bcrypt prefix
 * still verify. The stored value starts with the algorithm id (for example {@code {argon2}}), so the
 * algorithm can change later without a mass password reset.
 */
@Configuration
public class PasswordEncoderConfig {

    public static final String ARGON2_ID = "argon2";
    public static final String BCRYPT_ID = "bcrypt";

    private static final int ARGON2_SALT_LENGTH_BYTES = 16;
    private static final int ARGON2_HASH_LENGTH_BYTES = 32;

    /**
     * Builds the password encoder from the configured Argon2id cost.
     *
     * @param crmSecurityProperties holds the memory, iteration and lane settings
     * @return an encoder that creates Argon2id hashes and verifies Argon2id and bcrypt hashes
     */
    @Bean
    public PasswordEncoder passwordEncoder(CrmSecurityProperties crmSecurityProperties) {
        Map<String, PasswordEncoder> encodersById = new HashMap<>();
        encodersById.put(ARGON2_ID, new Argon2PasswordEncoder(
                ARGON2_SALT_LENGTH_BYTES,
                ARGON2_HASH_LENGTH_BYTES,
                crmSecurityProperties.argon2Parallelism(),
                crmSecurityProperties.argon2MemoryKib(),
                crmSecurityProperties.argon2Iterations()));
        encodersById.put(BCRYPT_ID, new BCryptPasswordEncoder());
        return new DelegatingPasswordEncoder(ARGON2_ID, encodersById);
    }
}
