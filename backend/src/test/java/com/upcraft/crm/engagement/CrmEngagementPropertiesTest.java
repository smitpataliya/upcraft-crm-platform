package com.upcraft.crm.engagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.upcraft.crm.engagement.config.CrmEngagementProperties;

/**
 * The engagement settings refuse a time zone the JVM does not know, so the application stops at start-up instead of
 * failing every queue request.
 */
class CrmEngagementPropertiesTest {

    private static final int SOME_LIMIT = 10;

    // A known zone name and an offset are accepted.
    @Test
    void queueZone_whenKnown_isAccepted() {
        assertThat(propertiesWithZone("Asia/Kolkata").queueZone()).isEqualTo("Asia/Kolkata");
        assertThat(propertiesWithZone("+05:30").queueZone()).isEqualTo("+05:30");
    }

    // A typo in the zone name is refused when the settings are built.
    @Test
    void queueZone_whenUnknown_isRefusedAtConstruction() {
        assertThatThrownBy(() -> propertiesWithZone("Asia/Kolkatta")).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("queue-zone");
    }

    /**
     * Builds settings that differ only in the queue zone.
     */
    private CrmEngagementProperties propertiesWithZone(String queueZone) {
        return new CrmEngagementProperties(SOME_LIMIT, SOME_LIMIT, SOME_LIMIT, SOME_LIMIT, SOME_LIMIT, SOME_LIMIT,
                queueZone);
    }
}
