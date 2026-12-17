package com.upcraft.crm.engagement.dto.response;

import java.time.Instant;
import java.util.UUID;

import org.springframework.modulith.NamedInterface;

/**
 * One responsible person as the screens show it.
 *
 * @param id the assignment id (used to remove it)
 * @param assigneeUserId the account of the responsible person; the screen shows the name from the member list
 * @param createdBy the account id of whoever made the assignment, as text, or "system"
 * @param createdAt when the person was assigned
 */
@NamedInterface("api")
public record AssignmentResponseDTO(UUID id, UUID assigneeUserId, String createdBy, Instant createdAt) {
}
