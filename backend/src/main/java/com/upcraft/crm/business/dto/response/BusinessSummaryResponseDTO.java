package com.upcraft.crm.business.dto.response;

/**
 * The counts shown on a business card. Leads and deals are added when those modules exist.
 *
 * @param contactCount how many contacts (active or not) the business has
 */
public record BusinessSummaryResponseDTO(long contactCount) {
}
