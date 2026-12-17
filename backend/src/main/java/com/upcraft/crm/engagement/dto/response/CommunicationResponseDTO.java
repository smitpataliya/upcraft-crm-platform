package com.upcraft.crm.engagement.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.modulith.NamedInterface;

import com.upcraft.crm.engagement.enums.CommunicationDirection;

/**
 * One logged conversation as the screens show it.
 *
 * @param id the conversation id
 * @param parentType the kind of record it belongs to
 * @param parentId the record it belongs to
 * @param type the kind of conversation
 * @param direction who started it
 * @param subject what it was about; render it as plain text only
 * @param agenda what was planned to talk about, or null
 * @param startedAt when it began
 * @param durationMinutes how long it lasted, or null
 * @param outcome how it ended, or null
 * @param comment what came of it, or null
 * @param loggedByUserId who logged it
 * @param followUpId the follow-up it belongs to, or null
 * @param contacts the contacts it involved
 * @param version the version to send back when changing it
 * @param createdAt when it was logged
 */
@NamedInterface("api")
public record CommunicationResponseDTO(UUID id, String parentType, UUID parentId, MasterItemSummaryDTO type,
        CommunicationDirection direction, String subject, String agenda, Instant startedAt, Integer durationMinutes,
        MasterItemSummaryDTO outcome, String comment, UUID loggedByUserId, UUID followUpId,
        List<ContactSummaryDTO> contacts, long version, Instant createdAt) {
}
