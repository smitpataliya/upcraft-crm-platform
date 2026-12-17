package com.upcraft.crm.inquiry.service;

import java.util.UUID;

import com.upcraft.crm.engagement.dto.request.CreateAssignmentRequestDTO;
import com.upcraft.crm.inquiry.dto.request.ChangeInquiryStatusRequestDTO;
import com.upcraft.crm.inquiry.dto.request.CloseInquiryRequestDTO;
import com.upcraft.crm.inquiry.dto.response.InquiryResponseDTO;

/**
 * The moves an inquiry makes through its statuses. Each move runs in one transaction with its history line and audit
 * entry, takes the parent lock of the engagement engine first, and refuses a closed inquiry.
 */
public interface InquiryWorkflowService {

    /**
     * Moves an inquiry to a status that means "being worked on" (a status of the ACTIVE group).
     *
     * @param inquiryId the inquiry
     * @param changeInquiryStatusRequestDTO the status and the version the editor loaded
     * @param actorUserId who changes it
     * @param tenantId the workspace
     * @return the changed inquiry
     */
    InquiryResponseDTO changeStatus(UUID inquiryId, ChangeInquiryStatusRequestDTO changeInquiryStatusRequestDTO,
            UUID actorUserId, UUID tenantId);

    /**
     * Makes a person responsible for an inquiry and, when the inquiry is still new, moves it to ASSIGNED. The
     * assignment, the status change and the history lines are stored together or not at all.
     *
     * @param inquiryId the inquiry
     * @param createAssignmentRequestDTO the person
     * @param actorUserId who assigns
     * @param tenantId the workspace
     * @return the inquiry
     */
    InquiryResponseDTO assignInquiry(UUID inquiryId, CreateAssignmentRequestDTO createAssignmentRequestDTO,
            UUID actorUserId, UUID tenantId);

    /**
     * Closes an inquiry with a reason. A closed inquiry is final.
     *
     * @param inquiryId the inquiry
     * @param closeInquiryRequestDTO the reason and the version the editor loaded
     * @param actorUserId who closes it
     * @param tenantId the workspace
     * @return the closed inquiry
     */
    InquiryResponseDTO closeInquiry(UUID inquiryId, CloseInquiryRequestDTO closeInquiryRequestDTO, UUID actorUserId,
            UUID tenantId);
}
