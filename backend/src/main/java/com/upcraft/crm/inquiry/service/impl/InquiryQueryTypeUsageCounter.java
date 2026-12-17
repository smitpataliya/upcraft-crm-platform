package com.upcraft.crm.inquiry.service.impl;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.upcraft.crm.inquiry.InquiryConstants;
import com.upcraft.crm.inquiry.repository.InquiryRepository;
import com.upcraft.crm.master.service.MasterUsageCounter;

/**
 * Tells the master-data engine how many inquiries use a query type item, so it refuses to delete a used item (the item
 * can only be deactivated).
 */
@Component
public class InquiryQueryTypeUsageCounter implements MasterUsageCounter {

    private final InquiryRepository inquiryRepository;

    /**
     * Creates the counter.
     *
     * @param inquiryRepository counts inquiries
     */
    public InquiryQueryTypeUsageCounter(InquiryRepository inquiryRepository) {
        this.inquiryRepository = inquiryRepository;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String typeCode() {
        return InquiryConstants.QUERY_TYPE_LIST_CODE;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public long countUsage(UUID masterItemId) {
        return inquiryRepository.countByQueryTypeItemId(masterItemId);
    }
}
