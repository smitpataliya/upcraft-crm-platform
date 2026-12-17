package com.upcraft.crm.engagement.dto.request;

import jakarta.validation.constraints.NotNull;

import org.springframework.modulith.NamedInterface;

/**
 * Body of a request that cancels an open follow-up.
 *
 * @param version the version the editor loaded; a different one means someone else changed it
 */
@NamedInterface("api")
public record CancelFollowUpRequestDTO(
        @NotNull(message = "Version is required")
        Long version) {
}
