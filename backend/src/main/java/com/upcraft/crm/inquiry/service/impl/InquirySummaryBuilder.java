package com.upcraft.crm.inquiry.service.impl;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.upcraft.crm.inquiry.dto.response.InquiryCategoryCountResponseDTO;
import com.upcraft.crm.inquiry.dto.response.InquiryStatusCountResponseDTO;
import com.upcraft.crm.inquiry.dto.response.InquirySummaryResponseDTO;
import com.upcraft.crm.inquiry.repository.InquiryRepository;
import com.upcraft.crm.inquiry.repository.InquiryStatusCount;
import com.upcraft.crm.master.service.MasterItemReference;
import com.upcraft.crm.master.service.MasterItemReferenceService;

/**
 * Builds the counts above the inquiry list with one grouped query and one batch read of the status items, however many
 * inquiries exist. Must run inside a transaction of the current workspace.
 */
@Component
public class InquirySummaryBuilder {

    private static final String NO_CATEGORY = "NONE";

    private final InquiryRepository inquiryRepository;
    private final MasterItemReferenceService masterItemReferenceService;

    /**
     * Creates the builder.
     *
     * @param inquiryRepository counts inquiries per status item
     * @param masterItemReferenceService reads the status items
     */
    public InquirySummaryBuilder(InquiryRepository inquiryRepository,
            MasterItemReferenceService masterItemReferenceService) {
        this.inquiryRepository = inquiryRepository;
        this.masterItemReferenceService = masterItemReferenceService;
    }

    /**
     * Builds the counts per status item and per status group, and the total.
     *
     * @return the summary; statuses and groups without inquiries are left out
     */
    public InquirySummaryResponseDTO build() {
        List<InquiryStatusCount> statusItemCounts = inquiryRepository.countByStatusItem();
        Map<UUID, MasterItemReference> itemsById = masterItemReferenceService.findItems(
                statusItemCounts.stream().map(InquiryStatusCount::getStatusItemId).toList());
        Map<String, Long> countsByCategory = new TreeMap<>();
        long totalCount = 0;
        List<InquiryStatusCountResponseDTO> statusCounts = new ArrayList<>();
        for (InquiryStatusCount statusItemCount : statusItemCounts) {
            MasterItemReference statusItem = itemsById.get(statusItemCount.getStatusItemId());
            String category = statusItem == null || statusItem.category() == null ? NO_CATEGORY
                    : statusItem.category();
            statusCounts.add(new InquiryStatusCountResponseDTO(statusItemCount.getStatusItemId(),
                    statusItem == null ? null : statusItem.code(), statusItem == null ? null : statusItem.label(),
                    statusItem == null ? null : statusItem.category(), statusItemCount.getInquiryCount()));
            countsByCategory.merge(category, statusItemCount.getInquiryCount(), Long::sum);
            totalCount += statusItemCount.getInquiryCount();
        }
        statusCounts.sort(Comparator.comparing(InquiryStatusCountResponseDTO::code,
                Comparator.nullsLast(Comparator.naturalOrder())));
        List<InquiryCategoryCountResponseDTO> categoryCounts = countsByCategory.entrySet().stream()
                .map(categoryEntry -> new InquiryCategoryCountResponseDTO(categoryEntry.getKey(),
                        categoryEntry.getValue()))
                .toList();
        return new InquirySummaryResponseDTO(totalCount, statusCounts, categoryCounts);
    }
}
