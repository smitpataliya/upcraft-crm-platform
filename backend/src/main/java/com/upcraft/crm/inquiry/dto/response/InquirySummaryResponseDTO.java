package com.upcraft.crm.inquiry.dto.response;

import java.util.List;

/**
 * The counts shown above the inquiry list. A status or group that has no inquiry is left out (its count is zero).
 *
 * @param totalCount all live inquiries of the workspace
 * @param statusCounts the count per status item
 * @param categoryCounts the count per status group
 */
public record InquirySummaryResponseDTO(long totalCount, List<InquiryStatusCountResponseDTO> statusCounts,
        List<InquiryCategoryCountResponseDTO> categoryCounts) {
}
