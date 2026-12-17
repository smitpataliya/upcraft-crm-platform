package com.upcraft.crm.business.dto.response;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One business as the screens show it.
 *
 * @param id the business id
 * @param name the business name
 * @param website the web address, or null
 * @param email the general email address, or null
 * @param phonePrimary the main phone number, or null
 * @param phoneSecondary the second phone number, or null
 * @param addressLine street and number, or null
 * @param city the city, or null
 * @param state the state or region, or null
 * @param country the country, or null
 * @param industry the industry, or null
 * @param services what the business does, or null
 * @param code the workspace's short code, or null
 * @param externalRef the id in another system, or null
 * @param active false when the business is deactivated (kept, hidden from pickers)
 * @param createdAt when the business was created
 * @param updatedAt when the business was last changed
 * @param version the version to send back when editing
 */
public record BusinessResponseDTO(UUID id, String name, @Schema(nullable = true) String website,
        @Schema(nullable = true) String email, @Schema(nullable = true) String phonePrimary,
        @Schema(nullable = true) String phoneSecondary, @Schema(nullable = true) String addressLine,
        @Schema(nullable = true) String city, @Schema(nullable = true) String state,
        @Schema(nullable = true) String country, @Schema(nullable = true) String industry,
        @Schema(nullable = true) String services, @Schema(nullable = true) String code,
        @Schema(nullable = true) String externalRef, boolean active, Instant createdAt, Instant updatedAt,
        long version) {
}
