package com.upcraft.crm.inquiry.service.impl;

import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.upcraft.crm.engagement.service.EngagementParentLookup;
import com.upcraft.crm.engagement.service.EngagementParentReference;
import com.upcraft.crm.iam.access.PageCode;
import com.upcraft.crm.inquiry.InquiryConstants;
import com.upcraft.crm.inquiry.repository.InquiryRepository;

/**
 * Tells the engagement engine whether an inquiry exists in the current workspace and whether it still accepts new
 * notes, assignments, follow-ups and conversations. The Inquiries page guards inquiries. An inquiry of another
 * workspace, or a deleted one, is not found.
 */
@Component
public class InquiryParentLookup implements EngagementParentLookup {

    private final InquiryRepository inquiryRepository;
    private final InquiryStatusResolver inquiryStatusResolver;

    /**
     * Creates the lookup.
     *
     * @param inquiryRepository reads inquiries
     * @param inquiryStatusResolver tells whether a status ends the inquiry
     */
    public InquiryParentLookup(InquiryRepository inquiryRepository, InquiryStatusResolver inquiryStatusResolver) {
        this.inquiryRepository = inquiryRepository;
        this.inquiryStatusResolver = inquiryStatusResolver;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String parentType() {
        return InquiryConstants.PARENT_TYPE;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public PageCode pageCode() {
        return PageCode.INQUIRIES;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<EngagementParentReference> findParent(UUID parentId) {
        return inquiryRepository.findById(parentId).map(inquiryEntity -> new EngagementParentReference(
                InquiryConstants.PARENT_TYPE, inquiryEntity.getId(), PageCode.INQUIRIES,
                inquiryStatusResolver.acceptsActivity(inquiryEntity.getStatusItemId())));
    }
}
