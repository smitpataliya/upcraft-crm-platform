package com.upcraft.crm.inquiry.dto.response;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * How many inquiries have one status.
 *
 * @param statusItemId the status item id
 * @param code the item code
 * @param label the text shown to people
 * @param category the group the status belongs to
 * @param inquiryCount how many live inquiries have this status
 */
public record InquiryStatusCountResponseDTO(UUID statusItemId, String code, String label,
        @Schema(nullable = true) String category, long inquiryCount) {
}
