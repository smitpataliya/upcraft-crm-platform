package com.upcraft.crm.inquiry.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.upcraft.crm.common.validation.PlainText;

/**
 * Body of {@code POST /api/v1/inquiries/{inquiryId}/close}: ends an inquiry. A closed inquiry is final.
 *
 * @param reason why the inquiry is closed (required, 1 to 500 characters)
 * @param version the version the editor loaded (required); a stale one gets 409
 */
public record CloseInquiryRequestDTO(
        @NotBlank(message = "Reason is required")
        @Size(max = 500, message = "Reason must be at most 500 characters")
        @PlainText(allowLineBreaks = true)
        String reason,

        @NotNull(message = "Version is required")
        Long version) {
}
