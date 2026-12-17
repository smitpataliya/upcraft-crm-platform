package com.upcraft.crm.engagement.dto.request;

import java.time.Instant;

import jakarta.validation.constraints.NotNull;

import org.springframework.modulith.NamedInterface;

/**
 * Body of a request that moves an open follow-up to another date. The old follow-up becomes RESCHEDULED and a new one is
 * scheduled on the new date.
 *
 * @param scheduledAt the new date and time (required)
 * @param version the version the editor loaded; a different one means someone else changed it
 */
@NamedInterface("api")
public record RescheduleFollowUpRequestDTO(
        @NotNull(message = "Date and time are required")
        Instant scheduledAt,
        @NotNull(message = "Version is required")
        Long version) {
}
