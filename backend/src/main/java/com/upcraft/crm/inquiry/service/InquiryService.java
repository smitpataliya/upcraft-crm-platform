package com.upcraft.crm.inquiry.service;

import java.util.UUID;

import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.inquiry.dto.request.CreateInquiryRequestDTO;
import com.upcraft.crm.inquiry.dto.request.InquiryListQueryDTO;
import com.upcraft.crm.inquiry.dto.request.UpdateInquiryRequestDTO;
import com.upcraft.crm.inquiry.dto.response.InquiryResponseDTO;
import com.upcraft.crm.inquiry.dto.response.InquirySummaryResponseDTO;

/**
 * Inquiries of the signed-in workspace: reading the list, the counts and one inquiry, entering one by hand, and
 * changing the fields staff may change. The status flow (change, assign, close) is in {@link InquiryWorkflowService}.
 */
public interface InquiryService {

    /**
     * Lists inquiries.
     *
     * @param inquiryListQueryDTO the filters, paging and sorting
     * @return one page, newest first by default
     */
    PageResponseDTO<InquiryResponseDTO> listInquiries(InquiryListQueryDTO inquiryListQueryDTO);

    /**
     * Returns one inquiry.
     *
     * @param inquiryId the inquiry
     * @return the inquiry
     */
    InquiryResponseDTO getInquiry(UUID inquiryId);

    /**
     * Counts the workspace's inquiries per status and per status group.
     *
     * @return the counts
     */
    InquirySummaryResponseDTO getSummary();

    /**
     * Enters an inquiry by hand: status NEW, source MANUAL, the next number of the workspace.
     *
     * @param createInquiryRequestDTO the fields
     * @param actorUserId who creates it
     * @param tenantId the workspace
     * @return the new inquiry
     */
    InquiryResponseDTO createInquiry(CreateInquiryRequestDTO createInquiryRequestDTO, UUID actorUserId,
            UUID tenantId);

    /**
     * Changes the business link, the query type and the company name of an open inquiry.
     *
     * @param inquiryId the inquiry
     * @param updateInquiryRequestDTO the three fields and the version the editor loaded
     * @param actorUserId who changes it
     * @param tenantId the workspace
     * @return the changed inquiry
     */
    InquiryResponseDTO updateInquiry(UUID inquiryId, UpdateInquiryRequestDTO updateInquiryRequestDTO,
            UUID actorUserId, UUID tenantId);
}
