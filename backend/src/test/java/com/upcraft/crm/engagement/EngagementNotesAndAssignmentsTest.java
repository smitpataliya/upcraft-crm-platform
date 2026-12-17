package com.upcraft.crm.engagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.engagement.support.AbstractEngagementIntegrationTest;

/**
 * Notes and responsible persons: what is stored, what the history says, and which requests are refused. The limits are
 * set small for this class so the limit rules can be reached with a few requests.
 */
class EngagementNotesAndAssignmentsTest extends AbstractEngagementIntegrationTest {

    private static final int NOTE_LIMIT = 3;
    private static final int ASSIGNEE_LIMIT = 2;
    private static final int TOO_LONG_NOTE_LENGTH = 4001;

    /**
     * Sets the per-parent limits low for this class's application context.
     *
     * @param dynamicPropertyRegistry registry that receives the settings
     */
    @DynamicPropertySource
    static void registerSmallLimits(DynamicPropertyRegistry dynamicPropertyRegistry) {
        dynamicPropertyRegistry.add("crm.engagement.max-notes-per-parent", () -> String.valueOf(NOTE_LIMIT));
        dynamicPropertyRegistry.add("crm.engagement.max-assignees-per-parent", () -> String.valueOf(ASSIGNEE_LIMIT));
    }

    // A note is stored with its author, listed, and written to the history without repeating its text.
    @Test
    void addNote_whenValid_storesNoteAndHistoryLineWithoutTheText() throws Exception {
        Workspace workspace = createWorkspace("Notes Workspace");
        UUID parentId = newParent(workspace);

        JsonNode createdNote = addNote(workspace.adminBearer(), parentId, "  Customer wants a demo on Friday  ");

        assertThat(createdNote.get("body").asString()).isEqualTo("Customer wants a demo on Friday");
        send(getRequest(engagementUrl(parentId, "notes")), workspace.adminBearer(), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(createdNote.get("id").asString()));
        assertThat(storedEventTypes(parentId)).isEqualTo("NOTE_ADDED");
        assertThat(readSuperuserString("select summary || '|' || reference_id::text from history_event "
                + "where parent_id = ?", parentId)).isEqualTo("Note added|" + createdNote.get("id").asString());
    }

    // A blank note, a note over 4000 characters and a note with a control character are refused with 400.
    @Test
    void addNote_whenTextIsNotUsable_returns400() throws Exception {
        Workspace workspace = createWorkspace("Bad Notes Workspace");
        UUID parentId = newParent(workspace);

        for (String unusableText : List.of("   ", "x".repeat(TOO_LONG_NOTE_LENGTH), "bell\u0007character")) {
            send(post(engagementUrl(parentId, "notes")), workspace.adminBearer(),
                    json(Map.of("body", unusableText))).andExpect(status().isBadRequest());
        }

        assertThat(countStoredRows("note", parentId)).isZero();
    }

    // The fourth note of a parent is refused when the limit is three.
    @Test
    void addNote_whenLimitIsReached_returns409() throws Exception {
        Workspace workspace = createWorkspace("Note Limit Workspace");
        UUID parentId = newParent(workspace);
        for (int noteNumber = 1; noteNumber <= NOTE_LIMIT; noteNumber++) {
            addNote(workspace.adminBearer(), parentId, "Note " + noteNumber);
        }

        send(post(engagementUrl(parentId, "notes")), workspace.adminBearer(), json(Map.of("body", "One too many")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ENGAGEMENT_LIMIT_REACHED"));

        assertThat(countStoredRows("note", parentId)).isEqualTo(NOTE_LIMIT);
    }

    // An active member can be assigned; the assignment is listed and the history names the person.
    @Test
    void assign_whenPersonIsAnActiveMember_storesAssignmentAndHistoryLine() throws Exception {
        Workspace workspace = createWorkspace("Assign Workspace");
        UUID parentId = newParent(workspace);
        UUID memberUserId = newMemberUserId(workspace.tenantId());

        JsonNode assignment = assign(workspace.adminBearer(), parentId, memberUserId);

        assertThat(assignment.get("assigneeUserId").asString()).isEqualTo(memberUserId.toString());
        send(getRequest(engagementUrl(parentId, "assignments")), workspace.adminBearer(), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        assertThat(readSuperuserString("select event_type || '|' || reference_id::text from history_event "
                + "where parent_id = ?", parentId)).isEqualTo("ASSIGNEE_ADDED|" + memberUserId);
    }

    // A random account, or a member of another business, cannot be assigned (400), and nothing is stored.
    @Test
    void assign_whenPersonIsNotAnActiveMemberHere_returns400() throws Exception {
        Workspace workspace = createWorkspace("Strangers Workspace");
        Workspace otherWorkspace = createWorkspace("Other Members Workspace");
        UUID parentId = newParent(workspace);
        UUID memberOfOtherBusiness = newMemberUserId(otherWorkspace.tenantId());

        for (UUID stranger : List.of(UUID.randomUUID(), memberOfOtherBusiness)) {
            send(post(engagementUrl(parentId, "assignments")), workspace.adminBearer(),
                    json(Map.of("assigneeUserId", stranger.toString()))).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("ENGAGEMENT_ASSIGNEE_INVALID"));
        }

        assertThat(countStoredRows("assignment", parentId)).isZero();
    }

    // The same person twice gives 409; a third person over the limit of two gives 409.
    @Test
    void assign_whenAlreadyAssignedOrOverTheLimit_returns409() throws Exception {
        Workspace workspace = createWorkspace("Assign Rules Workspace");
        UUID parentId = newParent(workspace);
        UUID firstMember = newMemberUserId(workspace.tenantId());
        UUID secondMember = newMemberUserId(workspace.tenantId());
        UUID thirdMember = newMemberUserId(workspace.tenantId());
        assign(workspace.adminBearer(), parentId, firstMember);
        assign(workspace.adminBearer(), parentId, secondMember);

        send(post(engagementUrl(parentId, "assignments")), workspace.adminBearer(),
                json(Map.of("assigneeUserId", firstMember.toString()))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ENGAGEMENT_ASSIGNEE_ALREADY_ASSIGNED"));
        send(post(engagementUrl(parentId, "assignments")), workspace.adminBearer(),
                json(Map.of("assigneeUserId", thirdMember.toString()))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ENGAGEMENT_LIMIT_REACHED"));

        assertThat(countStoredRows("assignment", parentId)).isEqualTo(ASSIGNEE_LIMIT);
    }

    // Two requests that assign the same person at the same moment: one wins, one gets 409.
    @Test
    void assign_whenTheSamePersonIsAssignedTwiceAtOnce_exactlyOneSucceeds() throws Exception {
        Workspace workspace = createWorkspace("Parallel Assign Workspace");
        UUID parentId = newParent(workspace);
        String body = json(Map.of("assigneeUserId", newMemberUserId(workspace.tenantId()).toString()));
        Callable<Integer> assignRequest = () -> statusOf(post(engagementUrl(parentId, "assignments")),
                workspace.adminBearer(), body);

        List<Integer> statuses = runInParallel(List.of(assignRequest, assignRequest));

        assertThat(statuses).containsExactlyInAnyOrder(201, 409);
        assertThat(countStoredRows("assignment", parentId)).isEqualTo(1);
    }

    // Removing a person soft-deletes the assignment, writes the history line, and the person can be assigned again.
    @Test
    void unassign_whenAssignmentExists_softDeletesItAndAllowsAssigningAgain() throws Exception {
        Workspace workspace = createWorkspace("Unassign Workspace");
        UUID parentId = newParent(workspace);
        UUID memberUserId = newMemberUserId(workspace.tenantId());
        JsonNode assignment = assign(workspace.adminBearer(), parentId, memberUserId);

        send(deleteRequest(engagementUrl(parentId, "assignments") + "/" + assignment.get("id").asString()),
                workspace.adminBearer(), null).andExpect(status().isNoContent());

        send(getRequest(engagementUrl(parentId, "assignments")), workspace.adminBearer(), null)
                .andExpect(jsonPath("$.length()").value(0));
        assertThat(readSuperuserString("select status::text || '|' || (deleted_at is not null)::text "
                + "from assignment where id = ?::uuid", assignment.get("id").asString())).isEqualTo("9|true");
        assertThat(storedEventTypes(parentId)).isEqualTo("ASSIGNEE_ADDED,ASSIGNEE_REMOVED");
        assign(workspace.adminBearer(), parentId, memberUserId);
    }

    /**
     * Assigns a person through the endpoint and expects it to be created.
     */
    private JsonNode assign(String bearer, UUID parentId, UUID assigneeUserId) throws Exception {
        return readBody(send(post(engagementUrl(parentId, "assignments")), bearer,
                json(Map.of("assigneeUserId", assigneeUserId.toString()))).andExpect(status().isCreated())
                .andReturn());
    }
}
