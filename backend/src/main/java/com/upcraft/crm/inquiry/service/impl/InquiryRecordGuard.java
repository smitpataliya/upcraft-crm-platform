package com.upcraft.crm.inquiry.service.impl;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.common.exception.NotFoundException;
import com.upcraft.crm.inquiry.entity.InquiryEntity;
import com.upcraft.crm.inquiry.repository.InquiryRepository;

/**
 * The checks every change of one inquiry starts with: it exists in this workspace, the editor saw its latest version,
 * and it is not closed. Must run inside a transaction of the current workspace.
 */
@Component
public class InquiryRecordGuard {

    private final InquiryRepository inquiryRepository;
    private final InquiryStatusResolver inquiryStatusResolver;

    /**
     * Creates the guard.
     *
     * @param inquiryRepository reads inquiries
     * @param inquiryStatusResolver tells whether a status ends the inquiry
     */
    public InquiryRecordGuard(InquiryRepository inquiryRepository, InquiryStatusResolver inquiryStatusResolver) {
        this.inquiryRepository = inquiryRepository;
        this.inquiryStatusResolver = inquiryStatusResolver;
    }

    /**
     * Finds an inquiry of the current workspace; one of another workspace is "not found" too.
     *
     * @param inquiryId the inquiry
     * @return the inquiry
     * @throws NotFoundException when it does not exist here
     */
    public InquiryEntity requireInquiry(UUID inquiryId) {
        return inquiryRepository.findById(inquiryId).orElseThrow(() -> new NotFoundException(
                ErrorCode.RESOURCE_NOT_FOUND, "No such inquiry. inquiryId=" + inquiryId));
    }

    /**
     * Refuses the change when the editor loaded an older version than the stored one.
     *
     * @param inquiryEntity the stored inquiry
     * @param requestedVersion the version the editor sent
     * @throws ConflictException when the version is missing or stale
     */
    public void assertCurrentVersion(InquiryEntity inquiryEntity, Long requestedVersion) {
        if (requestedVersion == null || inquiryEntity.getVersion() != requestedVersion) {
            throw new ConflictException(ErrorCode.INQUIRY_VERSION_CONFLICT,
                    "Outdated inquiry version. inquiryId=" + inquiryEntity.getId());
        }
    }

    /**
     * Refuses the change when the inquiry is closed or converted (final states).
     *
     * @param inquiryEntity the stored inquiry
     * @throws ConflictException when the inquiry no longer accepts changes
     */
    public void assertNotClosed(InquiryEntity inquiryEntity) {
        if (!inquiryStatusResolver.acceptsActivity(inquiryEntity.getStatusItemId())) {
            throw new ConflictException(ErrorCode.INQUIRY_CLOSED,
                    "Inquiry is closed. inquiryId=" + inquiryEntity.getId());
        }
    }
}
