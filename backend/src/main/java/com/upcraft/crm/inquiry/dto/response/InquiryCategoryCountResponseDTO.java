package com.upcraft.crm.inquiry.dto.response;

/**
 * How many inquiries have a status of one group.
 *
 * @param category the group: OPEN, ACTIVE, CONVERTED or CLOSED
 * @param inquiryCount how many live inquiries have a status of this group
 */
public record InquiryCategoryCountResponseDTO(String category, long inquiryCount) {
}
