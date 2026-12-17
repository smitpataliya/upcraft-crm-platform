package com.upcraft.crm.engagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.engagement.support.AbstractEngagementIntegrationTest;

/**
 * EN-1 and EN-2 for follow-ups: a follow-up is reachable only under the parent it belongs to, and only for a parent that
 * exists in the workspace. A follow-up id of parent A used under parent B's path, a missing parent and a parent of
 * another workspace all give 404, and nothing is stored or changed.
 */
class FollowUpPathBindingTest extends AbstractEngagementIntegrationTest {

    private static final Duration ONE_DAY = Duration.ofDays(1);

    // EN-2: every change of parent A's follow-up through parent B's path gives 404 and leaves it open and unchanged.
    @Test
    void changeThroughAnotherParentsPath_returns404AndChangesNothing() throws Exception {
        Workspace workspace = createSeededWorkspace("Follow-up Path Workspace");
        UUID parentA = newParent(workspace);
        UUID parentB = newParent(workspace);
        JsonNode followUp = createFollowUp(workspace.adminBearer(), parentA,
                followUpFields(workspace.tenantId(), Instant.now().plus(ONE_DAY)));
        String followUpId = followUp.get("id").asString();
        Map<String, Object> versionBody = Map.of("version", followUp.get("version").asLong());
        Map<String, Object> completion = new LinkedHashMap<>(versionBody);
        completion.put("outcomeItemId", itemIdOf(workspace.tenantId(), "COMMUNICATION_OUTCOME", "CONNECTED")
                .toString());
        Map<String, Object> rescheduling = new LinkedHashMap<>(versionBody);
        rescheduling.put("scheduledAt", Instant.now().plus(ONE_DAY.multipliedBy(2)).toString());

        send(post(followUpActionUrl(parentB, followUpId, "complete")), workspace.adminBearer(), json(completion))
                .andExpect(status().isNotFound());
        send(post(followUpActionUrl(parentB, followUpId, "reschedule")), workspace.adminBearer(),
                json(rescheduling)).andExpect(status().isNotFound());
        send(post(followUpActionUrl(parentB, followUpId, "cancel")), workspace.adminBearer(), json(versionBody))
                .andExpect(status().isNotFound());

        assertThat(readSuperuserString("select follow_up_status || '|' || version from follow_up where id = ?::uuid",
                followUpId)).isEqualTo("SCHEDULED|" + followUp.get("version").asLong());
        assertThat(storedEventTypes(parentB)).isEmpty();
    }

    // EN-1: a parent nobody registered, or one of another workspace, gives 404 and nothing is stored.
    @Test
    void createFollowUp_whenParentIsMissingOrForeign_returns404AndStoresNothing() throws Exception {
        Workspace workspace = createSeededWorkspace("Follow-up Parent Workspace");
        Workspace otherWorkspace = createSeededWorkspace("Follow-up Foreign Parent Workspace");
        UUID missingParent = UUID.randomUUID();
        UUID foreignParent = newParent(otherWorkspace);
        String body = json(followUpFields(workspace.tenantId(), Instant.now().plus(ONE_DAY)));

        send(post(engagementUrl(missingParent, "follow-ups")), workspace.adminBearer(), body)
                .andExpect(status().isNotFound());
        send(post(engagementUrl(foreignParent, "follow-ups")), workspace.adminBearer(), body)
                .andExpect(status().isNotFound());
        send(getRequest(engagementUrl(foreignParent, "follow-ups")), workspace.adminBearer(), null)
                .andExpect(status().isNotFound());

        assertThat(countStoredRows("follow_up", missingParent)).isZero();
        assertThat(countStoredRows("follow_up", foreignParent)).isZero();
    }
}
