package com.upcraft.crm.engagement.dto.request;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.modulith.NamedInterface;

import com.upcraft.crm.common.validation.PlainText;

/**
 * Body of a request that schedules a follow-up on a parent record.
 *
 * @param subject what the follow-up is about (required)
 * @param description more detail, or null
 * @param modeItemId the follow-up mode (a FOLLOW_UP_MODE list item, required)
 * @param scheduledAt when it is due (required; a time in the past is allowed and shows as overdue)
 * @param assigneeUserId the member who must do it, or null for the person making the request
 * @param contactIds the contacts it involves, or null for none
 */
@NamedInterface("api")
public record CreateFollowUpRequestDTO(
        @NotBlank(message = "Subject is required")
        @Size(max = 200, message = "Subject must be at most 200 characters")
        @PlainText
        String subject,
        @Size(max = 2000, message = "Description must be at most 2000 characters")
        @PlainText(allowLineBreaks = true)
        String description,
        @NotNull(message = "Mode is required")
        UUID modeItemId,
        @NotNull(message = "Date and time are required")
        Instant scheduledAt,
        UUID assigneeUserId,
        @Size(max = 20, message = "At most 20 contacts")
        Set<UUID> contactIds) {
}
