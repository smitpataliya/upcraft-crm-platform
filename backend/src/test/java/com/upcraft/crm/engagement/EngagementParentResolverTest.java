package com.upcraft.crm.engagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.upcraft.crm.engagement.support.AbstractEngagementIntegrationTest;

/**
 * EN-1: a parent that does not exist in the business (missing, deleted, or in another business) is refused with 404 and
 * nothing is stored; a closed parent refuses new activity with 409 but stays readable.
 */
class EngagementParentResolverTest extends AbstractEngagementIntegrationTest {

    private static final String NOTE_TEXT = "Called the visitor back";

    // EN-1: a parent id nobody registered gives 404, and neither a note nor a history line is stored.
    @Test
    void addNote_whenParentDoesNotExist_returns404AndStoresNothing() throws Exception {
        Workspace workspace = createWorkspace("Missing Parent Workspace");
        UUID missingParentId = UUID.randomUUID();

        send(post(engagementUrl(missingParentId, "notes")), workspace.adminBearer(), noteBody())
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));

        assertThat(countStoredRows("note", missingParentId)).isZero();
        assertThat(countStoredRows("history_event", missingParentId)).isZero();
    }

    // EN-1: a parent that belongs to another business cannot be used, even with its real id.
    @Test
    void addNote_whenParentBelongsToAnotherBusiness_returns404AndStoresNothing() throws Exception {
        Workspace ownerWorkspace = createWorkspace("Owner Workspace");
        Workspace otherWorkspace = createWorkspace("Other Workspace");
        UUID parentId = newParent(ownerWorkspace);

        send(post(engagementUrl(parentId, "notes")), otherWorkspace.adminBearer(), noteBody())
                .andExpect(status().isNotFound());

        assertThat(countStoredRows("note", parentId)).isZero();
        assertThat(countStoredRows("history_event", parentId)).isZero();
    }

    // EN-1: a deleted parent is not found any more.
    @Test
    void addNote_whenParentIsDeleted_returns404() throws Exception {
        Workspace workspace = createWorkspace("Deleted Parent Workspace");
        UUID parentId = newParent(workspace);
        testParentLookup.deleteParent(parentId);

        send(post(engagementUrl(parentId, "notes")), workspace.adminBearer(), noteBody())
                .andExpect(status().isNotFound());

        assertThat(countStoredRows("note", parentId)).isZero();
    }

    // A closed parent refuses a note and an assignment with 409, and stays readable.
    @Test
    void write_whenParentIsClosed_returns409ButReadsStayOpen() throws Exception {
        Workspace workspace = createWorkspace("Closed Parent Workspace");
        UUID parentId = newParent(workspace);
        addNote(workspace.adminBearer(), parentId, NOTE_TEXT);
        testParentLookup.closeParent(parentId);
        String assignmentBody = json(Map.of("assigneeUserId", newMemberUserId(workspace.tenantId()).toString()));

        send(post(engagementUrl(parentId, "notes")), workspace.adminBearer(), noteBody())
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ENGAGEMENT_PARENT_CLOSED"));
        send(post(engagementUrl(parentId, "assignments")), workspace.adminBearer(), assignmentBody)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ENGAGEMENT_PARENT_CLOSED"));
        send(getRequest(engagementUrl(parentId, "notes")), workspace.adminBearer(), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        send(getRequest(engagementUrl(parentId, "timeline")), workspace.adminBearer(), null)
                .andExpect(status().isOk());

        assertThat(countStoredRows("note", parentId)).isEqualTo(1);
    }

    /**
     * Builds a valid note body.
     */
    private String noteBody() {
        return json(Map.of("body", NOTE_TEXT));
    }
}
