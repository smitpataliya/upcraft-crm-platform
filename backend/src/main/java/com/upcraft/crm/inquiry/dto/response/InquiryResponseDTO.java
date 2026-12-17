package com.upcraft.crm.inquiry.dto.response;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import com.upcraft.crm.inquiry.enums.InquirySource;

/**
 * One inquiry as the screens show it. The people assigned to it are read from the assignments endpoint.
 *
 * @param id the inquiry id
 * @param number the number shown to people, for example INQ-000042
 * @param source where the inquiry came from
 * @param requesterName who asked
 * @param requesterEmail the requester's email address
 * @param requesterPhone the requester's phone number, or null
 * @param companyName the company the requester named, or null
 * @param businessId the linked business, or null
 * @param businessName the linked business's name, or null
 * @param queryType the query type
 * @param status the status
 * @param subject the short title
 * @param message what the requester wrote
 * @param closedAt when the inquiry was closed, or null
 * @param closedByUserId who closed it, or null
 * @param closedReason why it was closed, or null
 * @param createdAt when the inquiry was created
 * @param updatedAt when the inquiry was last changed
 * @param version the version to send back when editing
 */
public record InquiryResponseDTO(UUID id, String number, InquirySource source, String requesterName,
        String requesterEmail, @Schema(nullable = true) String requesterPhone,
        @Schema(nullable = true) String companyName, @Schema(nullable = true) UUID businessId,
        @Schema(nullable = true) String businessName, InquiryItemResponseDTO queryType, InquiryStatusResponseDTO status,
        String subject, String message, @Schema(nullable = true) Instant closedAt,
        @Schema(nullable = true) UUID closedByUserId, @Schema(nullable = true) String closedReason,
        Instant createdAt, Instant updatedAt, long version) {
}
