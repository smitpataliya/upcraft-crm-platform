package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.Test;

import com.upcraft.crm.iam.config.CrmInvitationProperties;

/**
 * Review finding 6: the invitation validity must be between one hour and 30 days, so a typo can neither
 * create links that are born expired nor links that live for months.
 */
class CrmInvitationPropertiesTest {

    private static final String ACCEPT_URL = "https://app.example.com/accept-invitation";

    // The edges of the allowed range are accepted.
    @Test
    void validity_whenAtTheEdgesOfTheRange_isAccepted() {
        assertThat(new CrmInvitationProperties(ACCEPT_URL, Duration.ofHours(1)).validity())
                .isEqualTo(Duration.ofHours(1));
        assertThat(new CrmInvitationProperties(ACCEPT_URL, Duration.ofDays(30)).validity())
                .isEqualTo(Duration.ofDays(30));
    }

    // Zero, negative, too short and too long values stop the application from starting.
    @Test
    void validity_whenOutsideTheRange_isRefused() {
        assertThatThrownBy(() -> new CrmInvitationProperties(ACCEPT_URL, Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CrmInvitationProperties(ACCEPT_URL, Duration.ofHours(-1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CrmInvitationProperties(ACCEPT_URL, Duration.ofMinutes(59)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CrmInvitationProperties(ACCEPT_URL, Duration.ofDays(31)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
