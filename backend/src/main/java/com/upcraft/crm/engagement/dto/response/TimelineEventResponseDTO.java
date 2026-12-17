package com.upcraft.crm.engagement.dto.response;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.modulith.NamedInterface;

/**
 * One line of the history timeline.
 *
 * @param id the event id
 * @param eventType the event code, for example NOTE_ADDED; screens choose the icon and wording from it
 * @param summary a fixed short text
 * @param referenceId the note or assignment the event is about, or the person an assignment event is about; null when
 *         the event has none
 * @param actorUserId the account that did it; null for the system
 * @param occurredAt when it happened
 */
@NamedInterface("api")
public record TimelineEventResponseDTO(UUID id, String eventType, String summary,
        @Schema(nullable = true) UUID referenceId, @Schema(nullable = true) UUID actorUserId, Instant occurredAt) {
}
