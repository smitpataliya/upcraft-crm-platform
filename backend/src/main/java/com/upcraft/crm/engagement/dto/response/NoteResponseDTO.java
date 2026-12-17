package com.upcraft.crm.engagement.dto.response;

import java.time.Instant;
import java.util.UUID;

import org.springframework.modulith.NamedInterface;

/**
 * One note as the screens show it.
 *
 * @param id the note id
 * @param body the note text; render it as plain text only
 * @param createdBy the account id of the author as text, or "system"
 * @param createdAt when the note was written
 */
@NamedInterface("api")
public record NoteResponseDTO(UUID id, String body, String createdBy, Instant createdAt) {
}
