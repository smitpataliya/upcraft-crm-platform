package com.upcraft.crm.inquiry.dto.response;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * The status of an inquiry.
 *
 * @param id the status item id
 * @param code the item code
 * @param label the text shown to people
 * @param category the group the status belongs to: OPEN, ACTIVE, CONVERTED or CLOSED
 */
public record InquiryStatusResponseDTO(UUID id, String code, String label, @Schema(nullable = true) String category) {
}
