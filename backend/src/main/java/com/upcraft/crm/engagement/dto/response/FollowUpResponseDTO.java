package com.upcraft.crm.engagement.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.modulith.NamedInterface;

import com.upcraft.crm.engagement.enums.FollowUpStatus;

/**
 * One follow-up as the screens show it.
 *
 * @param id the follow-up id
 * @param parentType the kind of record it belongs to
 * @param parentId the record it belongs to
 * @param subject what it is about
 * @param description more detail, or null; render it as plain text only
 * @param mode the follow-up mode
 * @param scheduledAt when it is due
 * @param followUpStatus where it stands
 * @param overdue true when it is still SCHEDULED and its time has passed; worked out when read, never stored
 * @param assigneeUserId the member who must do it
 * @param outcome how it ended, or null while it is open
 * @param completedAt when it was completed, or null
 * @param completedByUserId who completed it, or null
 * @param completionNote what came of it, or null
 * @param previousFollowUpId the follow-up this one replaced when it was rescheduled, or null
 * @param contacts the contacts it involves
 * @param version the version to send back when changing it
 * @param createdAt when it was created
 */
@NamedInterface("api")
public record FollowUpResponseDTO(UUID id, String parentType, UUID parentId, String subject, String description,
        MasterItemSummaryDTO mode, Instant scheduledAt, FollowUpStatus followUpStatus, boolean overdue,
        UUID assigneeUserId, MasterItemSummaryDTO outcome, Instant completedAt, UUID completedByUserId,
        String completionNote, UUID previousFollowUpId, List<ContactSummaryDTO> contacts, long version,
        Instant createdAt) {
}
