package com.upcraft.crm.inquiry.controller;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.engagement.dto.request.CreateAssignmentRequestDTO;
import com.upcraft.crm.iam.access.AccessLevel;
import com.upcraft.crm.iam.access.PageCode;
import com.upcraft.crm.iam.access.RequiresAccess;
import com.upcraft.crm.iam.security.AuthenticatedUser;
import com.upcraft.crm.iam.security.CurrentUserResolver;
import com.upcraft.crm.inquiry.dto.request.ChangeInquiryStatusRequestDTO;
import com.upcraft.crm.inquiry.dto.request.CloseInquiryRequestDTO;
import com.upcraft.crm.inquiry.dto.request.CreateInquiryRequestDTO;
import com.upcraft.crm.inquiry.dto.request.InquiryListQueryDTO;
import com.upcraft.crm.inquiry.dto.request.UpdateInquiryRequestDTO;
import com.upcraft.crm.inquiry.dto.response.InquiryResponseDTO;
import com.upcraft.crm.inquiry.dto.response.InquirySummaryResponseDTO;
import com.upcraft.crm.inquiry.service.InquiryService;
import com.upcraft.crm.inquiry.service.InquiryWorkflowService;

/**
 * HTTP entry point for the inquiries of the signed-in workspace. Every endpoint needs the Inquiries page: Read for the
 * reads, Write for the rest. Only translates between HTTP and the inquiry services. The notes, follow-ups,
 * conversations, assignments list and timeline of an inquiry are in {@link InquiryEngagementController}.
 */
@RestController
@RequestMapping("/api/v1/inquiries")
@RequiredArgsConstructor
@Tag(name = "Inquiries")
public class InquiryController {

    private static final int DEFAULT_PAGE_SIZE = 20;

    private final InquiryService inquiryService;
    private final InquiryWorkflowService inquiryWorkflowService;
    private final CurrentUserResolver currentUserResolver;

    /**
     * Lists inquiries.
     *
     * @param status only inquiries with this status item
     * @param category only inquiries whose status is in this group: OPEN, ACTIVE, CONVERTED or CLOSED
     * @param q search text, matched against requester name, subject, company, number and email
     * @param assigneeId only inquiries this person is assigned to
     * @param from only inquiries created at or after this moment (ISO-8601)
     * @param to only inquiries created before this moment (ISO-8601)
     * @param page the zero-based page number
     * @param size the page size, 1 to 100
     * @param sortBy createdAt, number or requesterName
     * @param sortDirection ASC or DESC
     * @return 200 with one page; 400 for an unknown sort field or a page out of range
     */
    @GetMapping
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.READ)
    @Operation(summary = "List inquiries")
    public ResponseEntity<PageResponseDTO<InquiryResponseDTO>> listInquiries(
            @RequestParam(required = false) UUID status, @RequestParam(required = false) String category,
            @RequestParam(required = false) String q, @RequestParam(required = false) UUID assigneeId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "" + DEFAULT_PAGE_SIZE) int size,
            @RequestParam(required = false) String sortBy, @RequestParam(required = false) String sortDirection) {
        InquiryListQueryDTO inquiryListQueryDTO = new InquiryListQueryDTO(status, category, q, assigneeId, from, to,
                page, size, sortBy, sortDirection);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(inquiryService.listInquiries(inquiryListQueryDTO));
    }

    /**
     * Returns the counts shown above the list.
     *
     * @return 200 with the count per status and per status group
     */
    @GetMapping("/summary")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.READ)
    @Operation(summary = "Count inquiries per status and status group")
    public ResponseEntity<InquirySummaryResponseDTO> getSummary() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(inquiryService.getSummary());
    }

    /**
     * Returns one inquiry.
     *
     * @param inquiryId the inquiry
     * @return 200 with the inquiry; 404 when it does not exist in this workspace
     */
    @GetMapping("/{inquiryId}")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.READ)
    @Operation(summary = "Get one inquiry")
    public ResponseEntity<InquiryResponseDTO> getInquiry(@PathVariable UUID inquiryId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(inquiryService.getInquiry(inquiryId));
    }

    /**
     * Enters an inquiry by hand.
     *
     * @param createInquiryRequestDTO the fields
     * @return 201 with the new inquiry; 400 for invalid input, an unknown query type or an unusable business
     */
    @PostMapping
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.WRITE)
    @Operation(summary = "Create an inquiry")
    public ResponseEntity<InquiryResponseDTO> createInquiry(
            @Valid @RequestBody CreateInquiryRequestDTO createInquiryRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        InquiryResponseDTO createdInquiry = inquiryService.createInquiry(createInquiryRequestDTO, actor.userId(),
                actor.tenantId());
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(createdInquiry);
    }

    /**
     * Changes the business link, the query type and the company name of an inquiry.
     *
     * @param inquiryId the inquiry
     * @param updateInquiryRequestDTO the three fields and the version the editor loaded
     * @return 200 with the inquiry; 404 when unknown; 409 for a stale version or a closed inquiry
     */
    @PatchMapping("/{inquiryId}")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.WRITE)
    @Operation(summary = "Change an inquiry")
    public ResponseEntity<InquiryResponseDTO> updateInquiry(@PathVariable UUID inquiryId,
            @Valid @RequestBody UpdateInquiryRequestDTO updateInquiryRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(inquiryService.updateInquiry(inquiryId,
                updateInquiryRequestDTO, actor.userId(), actor.tenantId()));
    }

    /**
     * Moves an inquiry to a status that means "being worked on".
     *
     * @param inquiryId the inquiry
     * @param changeInquiryStatusRequestDTO the status and the version the editor loaded
     * @return 200 with the inquiry; 400 when the status cannot be chosen by hand; 409 for a stale version or a closed
     *         inquiry
     */
    @PostMapping("/{inquiryId}/status")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.WRITE)
    @Operation(summary = "Change the status of an inquiry")
    public ResponseEntity<InquiryResponseDTO> changeStatus(@PathVariable UUID inquiryId,
            @Valid @RequestBody ChangeInquiryStatusRequestDTO changeInquiryStatusRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(inquiryWorkflowService.changeStatus(
                inquiryId, changeInquiryStatusRequestDTO, actor.userId(), actor.tenantId()));
    }

    /**
     * Makes a person responsible for an inquiry; a new inquiry becomes ASSIGNED.
     *
     * @param inquiryId the inquiry
     * @param createAssignmentRequestDTO the person
     * @return 200 with the inquiry; 400 for a person who is not an active member; 409 when the person is already
     *         assigned or the inquiry is closed
     */
    @PostMapping("/{inquiryId}/assign")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.WRITE)
    @Operation(summary = "Assign a person to an inquiry")
    public ResponseEntity<InquiryResponseDTO> assignInquiry(@PathVariable UUID inquiryId,
            @Valid @RequestBody CreateAssignmentRequestDTO createAssignmentRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(inquiryWorkflowService.assignInquiry(
                inquiryId, createAssignmentRequestDTO, actor.userId(), actor.tenantId()));
    }

    /**
     * Closes an inquiry with a reason.
     *
     * @param inquiryId the inquiry
     * @param closeInquiryRequestDTO the reason and the version the editor loaded
     * @return 200 with the closed inquiry; 409 for a stale version or an inquiry that is already closed
     */
    @PostMapping("/{inquiryId}/close")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.WRITE)
    @Operation(summary = "Close an inquiry")
    public ResponseEntity<InquiryResponseDTO> closeInquiry(@PathVariable UUID inquiryId,
            @Valid @RequestBody CloseInquiryRequestDTO closeInquiryRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(inquiryWorkflowService.closeInquiry(
                inquiryId, closeInquiryRequestDTO, actor.userId(), actor.tenantId()));
    }
}
