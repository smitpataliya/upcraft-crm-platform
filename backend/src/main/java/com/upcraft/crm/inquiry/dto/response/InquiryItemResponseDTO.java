package com.upcraft.crm.inquiry.dto.response;

import java.util.UUID;

/**
 * A master list item shown next to an inquiry (its query type).
 *
 * @param id the item id
 * @param code the item code
 * @param label the text shown to people
 */
public record InquiryItemResponseDTO(UUID id, String code, String label) {
}
