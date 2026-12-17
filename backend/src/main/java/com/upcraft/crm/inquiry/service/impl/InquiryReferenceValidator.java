package com.upcraft.crm.inquiry.service.impl;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.upcraft.crm.business.service.BusinessReferenceService;
import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.BadRequestException;
import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.common.exception.NotFoundException;
import com.upcraft.crm.inquiry.InquiryConstants;
import com.upcraft.crm.master.service.MasterItemReference;
import com.upcraft.crm.master.service.MasterItemReferenceService;

/**
 * Checks the ids a request names (a query type item, a business) before an inquiry is stored. An id that does not exist
 * in the workspace, belongs to another list, or is inactive is a bad request, not a "not found" of the inquiry. Must
 * run inside a write transaction of the current workspace: the business check holds a shared row lock until the
 * transaction ends, so the business cannot be deleted in between.
 */
@Component
public class InquiryReferenceValidator {

    private final MasterItemReferenceService masterItemReferenceService;
    private final BusinessReferenceService businessReferenceService;

    /**
     * Creates the validator.
     *
     * @param masterItemReferenceService reads list items
     * @param businessReferenceService reads businesses
     */
    public InquiryReferenceValidator(MasterItemReferenceService masterItemReferenceService,
            BusinessReferenceService businessReferenceService) {
        this.masterItemReferenceService = masterItemReferenceService;
        this.businessReferenceService = businessReferenceService;
    }

    /**
     * Finds the query type item a request chose.
     *
     * @param queryTypeItemId the item
     * @return the item
     * @throws BadRequestException when it does not exist here, is of another list, or is inactive
     */
    public MasterItemReference requireActiveQueryType(UUID queryTypeItemId) {
        return masterItemReferenceService.findActiveItem(InquiryConstants.QUERY_TYPE_LIST_CODE, queryTypeItemId)
                .orElseThrow(() -> new BadRequestException(ErrorCode.INQUIRY_MASTER_ITEM_INVALID,
                        "Query type is not an active item. queryTypeItemId=" + queryTypeItemId));
    }

    /**
     * Checks that a business can be linked: it exists in this workspace, is not deleted and is active.
     *
     * @param businessId the business
     * @throws BadRequestException when it cannot be linked
     */
    public void requireLinkableBusiness(UUID businessId) {
        try {
            businessReferenceService.requireActiveBusiness(businessId);
        } catch (NotFoundException | ConflictException unlinkableBusiness) {
            throw new BadRequestException(ErrorCode.INQUIRY_BUSINESS_INVALID,
                    "Business cannot be linked. businessId=" + businessId);
        }
    }
}
