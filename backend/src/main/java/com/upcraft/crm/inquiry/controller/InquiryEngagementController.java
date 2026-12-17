package com.upcraft.crm.inquiry.controller;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.engagement.dto.request.CancelFollowUpRequestDTO;
import com.upcraft.crm.engagement.dto.request.CompleteFollowUpRequestDTO;
import com.upcraft.crm.engagement.dto.request.CreateCommunicationRequestDTO;
import com.upcraft.crm.engagement.dto.request.CreateFollowUpRequestDTO;
import com.upcraft.crm.engagement.dto.request.CreateNoteRequestDTO;
import com.upcraft.crm.engagement.dto.request.RescheduleFollowUpRequestDTO;
import com.upcraft.crm.engagement.dto.request.UpdateCommunicationRequestDTO;
import com.upcraft.crm.engagement.dto.request.UpdateFollowUpRequestDTO;
import com.upcraft.crm.engagement.dto.response.AssignmentResponseDTO;
import com.upcraft.crm.engagement.dto.response.CommunicationResponseDTO;
import com.upcraft.crm.engagement.dto.response.FollowUpResponseDTO;
import com.upcraft.crm.engagement.dto.response.NoteResponseDTO;
import com.upcraft.crm.engagement.dto.response.TimelinePageResponseDTO;
import com.upcraft.crm.engagement.service.AssignmentService;
import com.upcraft.crm.engagement.service.CommunicationLogService;
import com.upcraft.crm.engagement.service.FollowUpService;
import com.upcraft.crm.engagement.service.NoteService;
import com.upcraft.crm.engagement.service.TimelineService;
import com.upcraft.crm.iam.access.AccessLevel;
import com.upcraft.crm.iam.access.PageCode;
import com.upcraft.crm.iam.access.RequiresAccess;
import com.upcraft.crm.iam.security.AuthenticatedUser;
import com.upcraft.crm.iam.security.CurrentUserResolver;
import com.upcraft.crm.inquiry.InquiryConstants;

/**
 * The thin controller that gives an inquiry its notes, responsible persons, follow-ups, conversations and timeline
 * (ADR-0017). It fixes the parent type to INQUIRY, guards every method with the Inquiries page (Read for the reads, Write
 * for the rest) and hands the work to the engagement services. People are added through {@code POST
 * /api/v1/inquiries/{inquiryId}/assign}, which also moves a new inquiry to ASSIGNED, so there is no plain "add
 * assignment" endpoint here. A closed inquiry stays readable and refuses every write (the engine answers 409).
 */
@RestController
@RequestMapping("/api/v1/inquiries/{inquiryId}")
@RequiredArgsConstructor
@Tag(name = "Inquiry engagement")
public class InquiryEngagementController {

    private static final String PARENT_TYPE = InquiryConstants.PARENT_TYPE;
    private static final int DEFAULT_PAGE_SIZE = 20;

    private final NoteService noteService;
    private final AssignmentService assignmentService;
    private final TimelineService timelineService;
    private final FollowUpService followUpService;
    private final CommunicationLogService communicationLogService;
    private final CurrentUserResolver currentUserResolver;

    /**
     * Adds a note.
     *
     * @param inquiryId the inquiry
     * @param createNoteRequestDTO the note
     * @return 201 with the note
     */
    @PostMapping("/notes")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.WRITE)
    @Operation(summary = "Add a note to an inquiry")
    public ResponseEntity<NoteResponseDTO> addNote(@PathVariable UUID inquiryId,
            @Valid @RequestBody CreateNoteRequestDTO createNoteRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(
                noteService.addNote(PARENT_TYPE, inquiryId, createNoteRequestDTO, actor.userId(), actor.tenantId()));
    }

    /**
     * Lists the notes.
     *
     * @param inquiryId the inquiry
     * @param page the page
     * @param size the page size
     * @return 200 with a page of notes
     */
    @GetMapping("/notes")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.READ)
    @Operation(summary = "List the notes of an inquiry")
    public ResponseEntity<PageResponseDTO<NoteResponseDTO>> listNotes(@PathVariable UUID inquiryId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "" + DEFAULT_PAGE_SIZE) int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(noteService.listNotes(PARENT_TYPE, inquiryId, page, size));
    }

    /**
     * Removes a responsible person.
     *
     * @param inquiryId the inquiry
     * @param assignmentId the assignment
     * @return 204
     */
    @DeleteMapping("/assignments/{assignmentId}")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.WRITE)
    @Operation(summary = "Remove a person from an inquiry")
    public ResponseEntity<Void> unassign(@PathVariable UUID inquiryId, @PathVariable UUID assignmentId) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        assignmentService.unassign(PARENT_TYPE, inquiryId, assignmentId, actor.userId(), actor.tenantId());
        return ResponseEntity.noContent().build();
    }

    /**
     * Lists the responsible persons.
     *
     * @param inquiryId the inquiry
     * @return 200 with the assignments
     */
    @GetMapping("/assignments")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.READ)
    @Operation(summary = "List the people assigned to an inquiry")
    public ResponseEntity<List<AssignmentResponseDTO>> listAssignments(@PathVariable UUID inquiryId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(assignmentService.listAssignments(PARENT_TYPE, inquiryId));
    }

    /**
     * Schedules a follow-up.
     *
     * @param inquiryId the inquiry
     * @param createFollowUpRequestDTO the follow-up
     * @return 201 with the follow-up
     */
    @PostMapping("/follow-ups")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.WRITE)
    @Operation(summary = "Schedule a follow-up for an inquiry")
    public ResponseEntity<FollowUpResponseDTO> createFollowUp(@PathVariable UUID inquiryId,
            @Valid @RequestBody CreateFollowUpRequestDTO createFollowUpRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(
                followUpService.createFollowUp(PARENT_TYPE, inquiryId, createFollowUpRequestDTO, actor.userId(),
                        actor.tenantId()));
    }

    /**
     * Lists the follow-ups.
     *
     * @param inquiryId the inquiry
     * @param page the page
     * @param size the page size
     * @return 200 with a page of follow-ups
     */
    @GetMapping("/follow-ups")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.READ)
    @Operation(summary = "List the follow-ups of an inquiry")
    public ResponseEntity<PageResponseDTO<FollowUpResponseDTO>> listFollowUps(@PathVariable UUID inquiryId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "" + DEFAULT_PAGE_SIZE) int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(followUpService.listFollowUps(PARENT_TYPE, inquiryId, page, size));
    }

    /**
     * Changes an open follow-up.
     *
     * @param inquiryId the inquiry
     * @param followUpId the follow-up
     * @param updateFollowUpRequestDTO the fields
     * @return 200 with the follow-up
     */
    @PatchMapping("/follow-ups/{followUpId}")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.WRITE)
    @Operation(summary = "Change a follow-up of an inquiry")
    public ResponseEntity<FollowUpResponseDTO> updateFollowUp(@PathVariable UUID inquiryId,
            @PathVariable UUID followUpId, @Valid @RequestBody UpdateFollowUpRequestDTO updateFollowUpRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(followUpService.updateFollowUp(
                PARENT_TYPE, inquiryId, followUpId, updateFollowUpRequestDTO, actor.userId(), actor.tenantId()));
    }

    /**
     * Completes a follow-up.
     *
     * @param inquiryId the inquiry
     * @param followUpId the follow-up
     * @param completeFollowUpRequestDTO the outcome
     * @return 200 with the follow-up
     */
    @PostMapping("/follow-ups/{followUpId}/complete")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.WRITE)
    @Operation(summary = "Complete a follow-up of an inquiry")
    public ResponseEntity<FollowUpResponseDTO> completeFollowUp(@PathVariable UUID inquiryId,
            @PathVariable UUID followUpId,
            @Valid @RequestBody CompleteFollowUpRequestDTO completeFollowUpRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(followUpService.completeFollowUp(
                PARENT_TYPE, inquiryId, followUpId, completeFollowUpRequestDTO, actor.userId(), actor.tenantId()));
    }

    /**
     * Reschedules a follow-up.
     *
     * @param inquiryId the inquiry
     * @param followUpId the follow-up
     * @param rescheduleFollowUpRequestDTO the new date
     * @return 200 with the new follow-up
     */
    @PostMapping("/follow-ups/{followUpId}/reschedule")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.WRITE)
    @Operation(summary = "Reschedule a follow-up of an inquiry")
    public ResponseEntity<FollowUpResponseDTO> rescheduleFollowUp(@PathVariable UUID inquiryId,
            @PathVariable UUID followUpId,
            @Valid @RequestBody RescheduleFollowUpRequestDTO rescheduleFollowUpRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(followUpService.rescheduleFollowUp(
                PARENT_TYPE, inquiryId, followUpId, rescheduleFollowUpRequestDTO, actor.userId(), actor.tenantId()));
    }

    /**
     * Cancels a follow-up.
     *
     * @param inquiryId the inquiry
     * @param followUpId the follow-up
     * @param cancelFollowUpRequestDTO the version
     * @return 200 with the follow-up
     */
    @PostMapping("/follow-ups/{followUpId}/cancel")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.WRITE)
    @Operation(summary = "Cancel a follow-up of an inquiry")
    public ResponseEntity<FollowUpResponseDTO> cancelFollowUp(@PathVariable UUID inquiryId,
            @PathVariable UUID followUpId, @Valid @RequestBody CancelFollowUpRequestDTO cancelFollowUpRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(followUpService.cancelFollowUp(
                PARENT_TYPE, inquiryId, followUpId, cancelFollowUpRequestDTO, actor.userId(), actor.tenantId()));
    }

    /**
     * Logs a conversation.
     *
     * @param inquiryId the inquiry
     * @param createCommunicationRequestDTO the conversation
     * @return 201 with the conversation
     */
    @PostMapping("/communications")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.WRITE)
    @Operation(summary = "Log a conversation with an inquiry's requester")
    public ResponseEntity<CommunicationResponseDTO> logCommunication(@PathVariable UUID inquiryId,
            @Valid @RequestBody CreateCommunicationRequestDTO createCommunicationRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(
                communicationLogService.logCommunication(PARENT_TYPE, inquiryId, createCommunicationRequestDTO,
                        actor.userId(), actor.tenantId()));
    }

    /**
     * Lists the conversations.
     *
     * @param inquiryId the inquiry
     * @param page the page
     * @param size the page size
     * @return 200 with a page of conversations
     */
    @GetMapping("/communications")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.READ)
    @Operation(summary = "List the conversations of an inquiry")
    public ResponseEntity<PageResponseDTO<CommunicationResponseDTO>> listCommunications(
            @PathVariable UUID inquiryId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "" + DEFAULT_PAGE_SIZE) int size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(communicationLogService.listCommunications(PARENT_TYPE, inquiryId, page, size));
    }

    /**
     * Changes a conversation.
     *
     * @param inquiryId the inquiry
     * @param communicationLogId the conversation
     * @param updateCommunicationRequestDTO the fields
     * @return 200 with the conversation
     */
    @PatchMapping("/communications/{communicationLogId}")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.WRITE)
    @Operation(summary = "Change a conversation of an inquiry")
    public ResponseEntity<CommunicationResponseDTO> updateCommunication(@PathVariable UUID inquiryId,
            @PathVariable UUID communicationLogId,
            @Valid @RequestBody UpdateCommunicationRequestDTO updateCommunicationRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                communicationLogService.updateCommunication(PARENT_TYPE, inquiryId, communicationLogId,
                        updateCommunicationRequestDTO, actor.userId(), actor.tenantId()));
    }

    /**
     * Removes a conversation.
     *
     * @param inquiryId the inquiry
     * @param communicationLogId the conversation
     * @return 204
     */
    @DeleteMapping("/communications/{communicationLogId}")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.WRITE)
    @Operation(summary = "Remove a conversation of an inquiry")
    public ResponseEntity<Void> removeCommunication(@PathVariable UUID inquiryId,
            @PathVariable UUID communicationLogId) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        communicationLogService.removeCommunication(PARENT_TYPE, inquiryId, communicationLogId, actor.userId(),
                actor.tenantId());
        return ResponseEntity.noContent().build();
    }

    /**
     * Reads a page of the timeline.
     *
     * @param inquiryId the inquiry
     * @param types the event codes to show, or none for all
     * @param cursor the position after which to read, or none
     * @param size the page size, or none for the default
     * @return 200 with the page
     */
    @GetMapping("/timeline")
    @RequiresAccess(page = PageCode.INQUIRIES, level = AccessLevel.READ)
    @Operation(summary = "Read the timeline of an inquiry")
    public ResponseEntity<TimelinePageResponseDTO> readTimeline(@PathVariable UUID inquiryId,
            @RequestParam(required = false) Set<String> types, @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(timelineService.readTimeline(PARENT_TYPE, inquiryId, types, cursor, size));
    }
}
