package com.upcraft.crm.inquiry.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

/**
 * Body of {@code POST /api/v1/inquiries/{inquiryId}/status}: moves an inquiry to a status that means "being worked on".
 *
 * @param statusItemId an active item of the inquiry status list whose category is ACTIVE (required)
 * @param version the version the editor loaded (required); a stale one gets 409
 */
public record ChangeInquiryStatusRequestDTO(
        @NotNull(message = "Status is required")
        UUID statusItemId,

        @NotNull(message = "Version is required")
        Long version) {
}
