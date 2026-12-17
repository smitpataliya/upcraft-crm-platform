package com.upcraft.crm.engagement.dto.request;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.modulith.NamedInterface;

import com.upcraft.crm.common.validation.PlainText;
import com.upcraft.crm.engagement.enums.CommunicationDirection;

/**
 * Body of a request that logs a conversation on a parent record.
 *
 * @param typeItemId the kind of conversation (a COMMUNICATION_TYPE list item, required)
 * @param direction who started it (required)
 * @param subject what it was about (required)
 * @param agenda what was planned to talk about, or null
 * @param startedAt when it began (required)
 * @param durationMinutes how long it lasted (0 to 1440), or null
 * @param outcomeItemId how it ended (a COMMUNICATION_OUTCOME list item), or null
 * @param comment what came of it, or null
 * @param followUpId the follow-up of this parent it belongs to, or null
 * @param contactIds the contacts it involved, or null for none
 */
@NamedInterface("api")
public record CreateCommunicationRequestDTO(
        @NotNull(message = "Type is required")
        UUID typeItemId,
        @NotNull(message = "Direction is required")
        CommunicationDirection direction,
        @NotBlank(message = "Subject is required")
        @Size(max = 200, message = "Subject must be at most 200 characters")
        @PlainText
        String subject,
        @Size(max = 2000, message = "Agenda must be at most 2000 characters")
        @PlainText(allowLineBreaks = true)
        String agenda,
        @NotNull(message = "Start time is required")
        Instant startedAt,
        @Min(value = 0, message = "Duration cannot be negative")
        @Max(value = 1440, message = "Duration is at most 1440 minutes")
        Integer durationMinutes,
        UUID outcomeItemId,
        @Size(max = 2000, message = "Comment must be at most 2000 characters")
        @PlainText(allowLineBreaks = true)
        String comment,
        UUID followUpId,
        @Size(max = 20, message = "At most 20 contacts")
        Set<UUID> contactIds) {
}
