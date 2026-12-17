package com.upcraft.crm.engagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.engagement.support.AbstractEngagementIntegrationTest;

/**
 * EN-2: an engagement item is reachable only under the parent it belongs to. An assignment id of parent A used under
 * parent B's path is "not found" and nothing changes.
 */
class EngagementPathBindingTest extends AbstractEngagementIntegrationTest {

    // EN-2: removing parent A's assignment through parent B's path gives 404 and leaves the assignment in place.
    @Test
    void unassign_whenAssignmentBelongsToAnotherParent_returns404AndKeepsIt() throws Exception {
        Workspace workspace = createWorkspace("Path Binding Workspace");
        UUID parentA = newParent(workspace);
        UUID parentB = newParent(workspace);
        JsonNode assignmentOfParentA = readBody(send(post(engagementUrl(parentA, "assignments")),
                workspace.adminBearer(), json(Map.of("assigneeUserId",
                        newMemberUserId(workspace.tenantId()).toString())))
                .andExpect(status().isCreated()).andReturn());
        String assignmentId = assignmentOfParentA.get("id").asString();

        send(deleteRequest(engagementUrl(parentB, "assignments") + "/" + assignmentId), workspace.adminBearer(), null)
                .andExpect(status().isNotFound());

        assertThat(isAssignmentLive(assignmentId)).isTrue();
        assertThat(storedEventTypes(parentB)).isEmpty();
    }

    // An assignment id that does not exist at all gives 404 too.
    @Test
    void unassign_whenAssignmentDoesNotExist_returns404() throws Exception {
        Workspace workspace = createWorkspace("Unknown Assignment Workspace");
        UUID parentId = newParent(workspace);

        send(deleteRequest(engagementUrl(parentId, "assignments") + "/" + UUID.randomUUID()),
                workspace.adminBearer(), null).andExpect(status().isNotFound());
    }

    /**
     * Reads back whether an assignment row is still live (not soft-deleted).
     */
    private boolean isAssignmentLive(String assignmentId) {
        return "1".equals(readSuperuserString(
                "select count(*)::text from assignment where id = ?::uuid and deleted_at is null", assignmentId));
    }
}
