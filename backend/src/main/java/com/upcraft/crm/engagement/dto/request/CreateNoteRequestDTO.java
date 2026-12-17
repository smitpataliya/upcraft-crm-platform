package com.upcraft.crm.engagement.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.modulith.NamedInterface;

import com.upcraft.crm.common.validation.PlainText;

/**
 * Body of a request that adds a note to a parent record.
 *
 * @param body the note text (required); line breaks are allowed, other control characters are not
 */
@NamedInterface("api")
public record CreateNoteRequestDTO(
        @NotBlank(message = "Note text is required")
        @Size(max = 4000, message = "Note must be at most 4000 characters")
        @PlainText(allowLineBreaks = true)
        String body) {
}
