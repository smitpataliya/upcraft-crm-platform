package com.upcraft.crm.engagement.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.modulith.NamedInterface;

import com.upcraft.crm.common.validation.PlainText;

/**
 * Body of a request that completes an open follow-up.
 *
 * @param outcomeItemId how it ended (a COMMUNICATION_OUTCOME list item, required)
 * @param completionNote what came of it, or null
 * @param version the version the editor loaded; a different one means someone else changed it
 */
@NamedInterface("api")
public record CompleteFollowUpRequestDTO(
        @NotNull(message = "Outcome is required")
        UUID outcomeItemId,
        @Size(max = 2000, message = "Note must be at most 2000 characters")
        @PlainText(allowLineBreaks = true)
        String completionNote,
        @NotNull(message = "Version is required")
        Long version) {
}
