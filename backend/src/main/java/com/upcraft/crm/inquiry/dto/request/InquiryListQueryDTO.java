package com.upcraft.crm.inquiry.dto.request;

import java.time.Instant;
import java.util.UUID;

/**
 * What the inquiry list was asked for. Every filter is optional; the filters that are given must all match.
 *
 * @param statusItemId only inquiries with this status item
 * @param category only inquiries whose status is in this group (OPEN, ACTIVE, CONVERTED or CLOSED)
 * @param searchText matched against requester name, subject, company, number and requester email
 * @param assigneeUserId only inquiries this person is assigned to
 * @param createdFrom only inquiries created at or after this moment
 * @param createdTo only inquiries created before this moment
 * @param page the zero-based page number
 * @param size the page size, 1 to 100
 * @param sortBy createdAt, number or requesterName; the default is createdAt
 * @param sortDirection ASC or DESC; the default is DESC
 */
public record InquiryListQueryDTO(UUID statusItemId, String category, String searchText, UUID assigneeUserId,
        Instant createdFrom, Instant createdTo, int page, int size, String sortBy, String sortDirection) {
}
