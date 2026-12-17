package com.upcraft.crm.inquiry.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.upcraft.crm.common.validation.PlainText;

/**
 * Body of {@code PATCH /api/v1/inquiries/{inquiryId}}: the three fields staff may change. The request states all three;
 * an empty business link or company name clears it. The requester's details, the subject and the message cannot be
 * changed.
 *
 * @param businessId an existing, active business of this workspace, or none to leave the inquiry unlinked
 * @param queryTypeItemId an active item of the inquiry query type list (required)
 * @param companyName the company the requester names, free text
 * @param version the version the editor loaded (required); a stale one gets 409
 */
public record UpdateInquiryRequestDTO(
        UUID businessId,

        @NotNull(message = "Query type is required")
        UUID queryTypeItemId,

        @Size(max = 200, message = "Company name must be at most 200 characters")
        @PlainText
        String companyName,

        @NotNull(message = "Version is required")
        Long version) {
}
