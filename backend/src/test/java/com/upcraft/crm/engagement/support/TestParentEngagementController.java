package com.upcraft.crm.engagement.support;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Hidden;
import lombok.RequiredArgsConstructor;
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

import jakarta.validation.Valid;

import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.engagement.dto.request.CancelFollowUpRequestDTO;
import com.upcraft.crm.engagement.dto.request.CompleteFollowUpRequestDTO;
import com.upcraft.crm.engagement.dto.request.CreateAssignmentRequestDTO;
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

/**
 * TEST ONLY (lives in src/test, never packaged, hidden from the API document). The thin controller every parent module
 * will write for its own kind of parent: it fixes the parent type, guards each method with the parent's page, and
 * hands the work to the engagement services. Here the parent type is the test parent and the page is Contacts.
 */
@Hidden
@RestController
@RequestMapping("/api/v1/test-probe/engagement/{parentId}")
@RequiredArgsConstructor
public class TestParentEngagementController {

    private final NoteService noteService;
    private final AssignmentService assignmentService;
    private final TimelineService timelineService;
    private final FollowUpService followUpService;
    private final CommunicationLogService communicationLogService;
    private final CurrentUserResolver currentUserResolver;

    /**
     * Adds a note.
     *
     * @param parentId the parent
     * @param createNoteRequestDTO the note
     * @return 201 with the note
     */
    @PostMapping("/notes")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.WRITE)
    public ResponseEntity<NoteResponseDTO> addNote(@PathVariable UUID parentId,
            @Valid @RequestBody CreateNoteRequestDTO createNoteRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED).body(noteService.addNote(
                TestParentLookup.TEST_PARENT_TYPE, parentId, createNoteRequestDTO, actor.userId(), actor.tenantId()));
    }

    /**
     * Lists the notes.
     *
     * @param parentId the parent
     * @param page the page
     * @param size the page size
     * @return 200 with a page of notes
     */
    @GetMapping("/notes")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.READ)
    public ResponseEntity<PageResponseDTO<NoteResponseDTO>> listNotes(@PathVariable UUID parentId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(noteService.listNotes(TestParentLookup.TEST_PARENT_TYPE, parentId, page, size));
    }

    /**
     * Assigns a person.
     *
     * @param parentId the parent
     * @param createAssignmentRequestDTO the person
     * @return 201 with the assignment
     */
    @PostMapping("/assignments")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.WRITE)
    public ResponseEntity<AssignmentResponseDTO> assign(@PathVariable UUID parentId,
            @Valid @RequestBody CreateAssignmentRequestDTO createAssignmentRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED).body(assignmentService.assign(
                TestParentLookup.TEST_PARENT_TYPE, parentId, createAssignmentRequestDTO, actor.userId(),
                actor.tenantId()));
    }

    /**
     * Removes a person.
     *
     * @param parentId the parent
     * @param assignmentId the assignment
     * @return 204
     */
    @DeleteMapping("/assignments/{assignmentId}")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.WRITE)
    public ResponseEntity<Void> unassign(@PathVariable UUID parentId, @PathVariable UUID assignmentId) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        assignmentService.unassign(TestParentLookup.TEST_PARENT_TYPE, parentId, assignmentId, actor.userId(),
                actor.tenantId());
        return ResponseEntity.noContent().build();
    }

    /**
     * Lists the responsible persons.
     *
     * @param parentId the parent
     * @return 200 with the assignments
     */
    @GetMapping("/assignments")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.READ)
    public ResponseEntity<List<AssignmentResponseDTO>> listAssignments(@PathVariable UUID parentId) {
        return ResponseEntity.ok(assignmentService.listAssignments(TestParentLookup.TEST_PARENT_TYPE, parentId));
    }

    /**
     * Schedules a follow-up.
     *
     * @param parentId the parent
     * @param createFollowUpRequestDTO the follow-up
     * @return 201 with the follow-up
     */
    @PostMapping("/follow-ups")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.WRITE)
    public ResponseEntity<FollowUpResponseDTO> createFollowUp(@PathVariable UUID parentId,
            @Valid @RequestBody CreateFollowUpRequestDTO createFollowUpRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED).body(followUpService.createFollowUp(
                TestParentLookup.TEST_PARENT_TYPE, parentId, createFollowUpRequestDTO, actor.userId(),
                actor.tenantId()));
    }

    /**
     * Lists the follow-ups.
     *
     * @param parentId the parent
     * @param page the page
     * @param size the page size
     * @return 200 with a page of follow-ups
     */
    @GetMapping("/follow-ups")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.READ)
    public ResponseEntity<PageResponseDTO<FollowUpResponseDTO>> listFollowUps(@PathVariable UUID parentId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(followUpService.listFollowUps(TestParentLookup.TEST_PARENT_TYPE, parentId, page,
                size));
    }

    /**
     * Changes an open follow-up.
     *
     * @param parentId the parent
     * @param followUpId the follow-up
     * @param updateFollowUpRequestDTO the fields
     * @return 200 with the follow-up
     */
    @PatchMapping("/follow-ups/{followUpId}")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.WRITE)
    public ResponseEntity<FollowUpResponseDTO> updateFollowUp(@PathVariable UUID parentId,
            @PathVariable UUID followUpId, @Valid @RequestBody UpdateFollowUpRequestDTO updateFollowUpRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok(followUpService.updateFollowUp(TestParentLookup.TEST_PARENT_TYPE, parentId,
                followUpId, updateFollowUpRequestDTO, actor.userId(), actor.tenantId()));
    }

    /**
     * Completes a follow-up.
     *
     * @param parentId the parent
     * @param followUpId the follow-up
     * @param completeFollowUpRequestDTO the outcome
     * @return 200 with the follow-up
     */
    @PostMapping("/follow-ups/{followUpId}/complete")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.WRITE)
    public ResponseEntity<FollowUpResponseDTO> completeFollowUp(@PathVariable UUID parentId,
            @PathVariable UUID followUpId,
            @Valid @RequestBody CompleteFollowUpRequestDTO completeFollowUpRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok(followUpService.completeFollowUp(TestParentLookup.TEST_PARENT_TYPE, parentId,
                followUpId, completeFollowUpRequestDTO, actor.userId(), actor.tenantId()));
    }

    /**
     * Reschedules a follow-up.
     *
     * @param parentId the parent
     * @param followUpId the follow-up
     * @param rescheduleFollowUpRequestDTO the new date
     * @return 200 with the new follow-up
     */
    @PostMapping("/follow-ups/{followUpId}/reschedule")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.WRITE)
    public ResponseEntity<FollowUpResponseDTO> rescheduleFollowUp(@PathVariable UUID parentId,
            @PathVariable UUID followUpId,
            @Valid @RequestBody RescheduleFollowUpRequestDTO rescheduleFollowUpRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok(followUpService.rescheduleFollowUp(TestParentLookup.TEST_PARENT_TYPE, parentId,
                followUpId, rescheduleFollowUpRequestDTO, actor.userId(), actor.tenantId()));
    }

    /**
     * Cancels a follow-up.
     *
     * @param parentId the parent
     * @param followUpId the follow-up
     * @param cancelFollowUpRequestDTO the version
     * @return 200 with the follow-up
     */
    @PostMapping("/follow-ups/{followUpId}/cancel")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.WRITE)
    public ResponseEntity<FollowUpResponseDTO> cancelFollowUp(@PathVariable UUID parentId,
            @PathVariable UUID followUpId, @Valid @RequestBody CancelFollowUpRequestDTO cancelFollowUpRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok(followUpService.cancelFollowUp(TestParentLookup.TEST_PARENT_TYPE, parentId,
                followUpId, cancelFollowUpRequestDTO, actor.userId(), actor.tenantId()));
    }

    /**
     * Logs a conversation.
     *
     * @param parentId the parent
     * @param createCommunicationRequestDTO the conversation
     * @return 201 with the conversation
     */
    @PostMapping("/communications")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.WRITE)
    public ResponseEntity<CommunicationResponseDTO> logCommunication(@PathVariable UUID parentId,
            @Valid @RequestBody CreateCommunicationRequestDTO createCommunicationRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.status(HttpStatus.CREATED).body(communicationLogService.logCommunication(
                TestParentLookup.TEST_PARENT_TYPE, parentId, createCommunicationRequestDTO, actor.userId(),
                actor.tenantId()));
    }

    /**
     * Lists the conversations.
     *
     * @param parentId the parent
     * @param page the page
     * @param size the page size
     * @return 200 with a page of conversations
     */
    @GetMapping("/communications")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.READ)
    public ResponseEntity<PageResponseDTO<CommunicationResponseDTO>> listCommunications(
            @PathVariable UUID parentId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(communicationLogService.listCommunications(TestParentLookup.TEST_PARENT_TYPE,
                parentId, page, size));
    }

    /**
     * Changes a conversation.
     *
     * @param parentId the parent
     * @param communicationLogId the conversation
     * @param updateCommunicationRequestDTO the fields
     * @return 200 with the conversation
     */
    @PatchMapping("/communications/{communicationLogId}")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.WRITE)
    public ResponseEntity<CommunicationResponseDTO> updateCommunication(@PathVariable UUID parentId,
            @PathVariable UUID communicationLogId,
            @Valid @RequestBody UpdateCommunicationRequestDTO updateCommunicationRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok(communicationLogService.updateCommunication(TestParentLookup.TEST_PARENT_TYPE,
                parentId, communicationLogId, updateCommunicationRequestDTO, actor.userId(), actor.tenantId()));
    }

    /**
     * Removes a conversation.
     *
     * @param parentId the parent
     * @param communicationLogId the conversation
     * @return 204
     */
    @DeleteMapping("/communications/{communicationLogId}")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.WRITE)
    public ResponseEntity<Void> removeCommunication(@PathVariable UUID parentId,
            @PathVariable UUID communicationLogId) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        communicationLogService.removeCommunication(TestParentLookup.TEST_PARENT_TYPE, parentId, communicationLogId,
                actor.userId(), actor.tenantId());
        return ResponseEntity.noContent().build();
    }

    /**
     * Reads a page of the timeline.
     *
     * @param parentId the parent
     * @param types the event codes to show, or none for all
     * @param cursor the position after which to read, or none
     * @param size the page size, or none for the default
     * @return 200 with the page
     */
    @GetMapping("/timeline")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.READ)
    public ResponseEntity<TimelinePageResponseDTO> readTimeline(@PathVariable UUID parentId,
            @RequestParam(required = false) Set<String> types, @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(timelineService.readTimeline(TestParentLookup.TEST_PARENT_TYPE, parentId, types,
                cursor, size));
    }
}
