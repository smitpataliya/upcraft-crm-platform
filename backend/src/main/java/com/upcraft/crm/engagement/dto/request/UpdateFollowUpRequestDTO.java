package com.upcraft.crm.engagement.dto.request;

import java.util.Set;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.modulith.NamedInterface;

import com.upcraft.crm.common.validation.PlainText;

/**
 * Body of a request that changes an open follow-up. Moving it to another date is a separate request (reschedule).
 *
 * @param subject what the follow-up is about (required)
 * @param description more detail, or null
 * @param modeItemId the follow-up mode (required)
 * @param assigneeUserId the member who must do it (required)
 * @param contactIds the contacts it involves; replaces the earlier set, null means none
 * @param version the version the editor loaded; a different one means someone else changed it
 */
@NamedInterface("api")
public record UpdateFollowUpRequestDTO(
        @NotBlank(message = "Subject is required")
        @Size(max = 200, message = "Subject must be at most 200 characters")
        @PlainText
        String subject,
        @Size(max = 2000, message = "Description must be at most 2000 characters")
        @PlainText(allowLineBreaks = true)
        String description,
        @NotNull(message = "Mode is required")
        UUID modeItemId,
        @NotNull(message = "Assignee is required")
        UUID assigneeUserId,
        @Size(max = 20, message = "At most 20 contacts")
        Set<UUID> contactIds,
        @NotNull(message = "Version is required")
        Long version) {
}
