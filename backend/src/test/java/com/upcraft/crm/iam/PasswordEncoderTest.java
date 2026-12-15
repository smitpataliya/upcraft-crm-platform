package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.upcraft.crm.iam.config.PasswordEncoderConfig;
import com.upcraft.crm.iam.support.TestSecurityProperties;

/**
 * L-6 (ADR-0009): new hashes are Argon2id, old bcrypt hashes still verify and are marked for
 * upgrade, a wrong password fails. Also measures how long one hash and one check take with the
 * configured cost and logs the numbers, which are then recorded in ADR-0009. No database needed.
 */
@Slf4j
class PasswordEncoderTest {

    private static final int MEASURED_RUNS = 7;
    private static final String PASSWORD = "correct-horse-battery-staple";

    private final PasswordEncoder passwordEncoder =
            new PasswordEncoderConfig().passwordEncoder(TestSecurityProperties.defaults());

    // A new hash carries the Argon2 prefix and verifies only the right password.
    @Test
    void encode_whenNewHash_usesArgon2AndVerifiesOnlyRightPassword() {
        String hash = passwordEncoder.encode(PASSWORD);

        assertThat(hash).startsWith("{argon2}");
        assertThat(passwordEncoder.matches(PASSWORD, hash)).isTrue();
        assertThat(passwordEncoder.matches("wrong-password", hash)).isFalse();
        assertThat(passwordEncoder.upgradeEncoding(hash)).isFalse();
    }

    // A bcrypt hash made before the switch still verifies and is flagged for re-hashing.
    @Test
    void matches_whenHashIsBcrypt_verifiesAndRequestsUpgrade() {
        String bcryptHash = "{bcrypt}" + new BCryptPasswordEncoder().encode(PASSWORD);

        assertThat(passwordEncoder.matches(PASSWORD, bcryptHash)).isTrue();
        assertThat(passwordEncoder.matches("wrong-password", bcryptHash)).isFalse();
        assertThat(passwordEncoder.upgradeEncoding(bcryptHash)).isTrue();
    }

    // Measures hash and check time on this machine (a number for ADR-0009, not an assertion about production).
    @Test
    void argon2Cost_whenMeasured_logsMedianTimeForHashAndCheck() {
        List<Long> hashMillis = new ArrayList<>();
        List<Long> checkMillis = new ArrayList<>();
        String hash = passwordEncoder.encode(PASSWORD);
        for (int run = 0; run < MEASURED_RUNS; run++) {
            long hashStart = System.nanoTime();
            passwordEncoder.encode(PASSWORD);
            hashMillis.add(Duration.ofNanos(System.nanoTime() - hashStart).toMillis());
            long checkStart = System.nanoTime();
            passwordEncoder.matches(PASSWORD, hash);
            checkMillis.add(Duration.ofNanos(System.nanoTime() - checkStart).toMillis());
        }
        Collections.sort(hashMillis);
        Collections.sort(checkMillis);

        log.info("ARGON2_MEASUREMENT memoryKib=19456 iterations=2 parallelism=1 medianHashMs={} medianCheckMs={} runs={}",
                hashMillis.get(MEASURED_RUNS / 2), checkMillis.get(MEASURED_RUNS / 2), MEASURED_RUNS);
        assertThat(checkMillis.get(MEASURED_RUNS / 2)).isPositive();
    }
}
