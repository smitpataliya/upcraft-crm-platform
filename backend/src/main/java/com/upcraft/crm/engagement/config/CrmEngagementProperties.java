package com.upcraft.crm.engagement.config;

import java.time.DateTimeException;
import java.time.ZoneId;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Settings of the engagement engine.
 *
 * @param maxAssigneesPerParent most responsible persons one parent record may have
 * @param maxNotesPerParent most notes one parent record may hold
 * @param timelineDefaultPageSize how many history events a timeline page holds when the caller names no size
 * @param timelineMaxPageSize the largest timeline page a caller may ask for; a larger request is refused
 * @param maxFollowUpsPerParent most follow-ups (open or finished) one parent record may hold
 * @param maxCommunicationsPerParent most logged conversations one parent record may hold
 * @param queueZone the time zone that decides where "today" begins and ends in the follow-up queue
 */
@Validated
@ConfigurationProperties(prefix = "crm.engagement")
public record CrmEngagementProperties(@Min(1) @DefaultValue("10") int maxAssigneesPerParent,
        @Min(1) @DefaultValue("1000") int maxNotesPerParent,
        @Min(1) @DefaultValue("50") int timelineDefaultPageSize,
        @Min(1) @DefaultValue("100") int timelineMaxPageSize,
        @Min(1) @DefaultValue("500") int maxFollowUpsPerParent,
        @Min(1) @DefaultValue("1000") int maxCommunicationsPerParent,
        @NotBlank @DefaultValue("UTC") String queueZone) {

    /**
     * Refuses a time zone the JVM does not know, so a typo stops the application at start-up instead of failing every
     * queue request later.
     */
    public CrmEngagementProperties {
        try {
            ZoneId.of(queueZone);
        } catch (DateTimeException unknownZone) {
            throw new IllegalArgumentException("crm.engagement.queue-zone is not a known time zone", unknownZone);
        }
    }
}
