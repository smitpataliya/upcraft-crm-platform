package com.upcraft.crm.engagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
 * Master data (MD-5) meets engagement: a follow-up mode, a communication type or a communication outcome that a
 * follow-up or conversation uses cannot be deleted (409 MASTER_ITEM_IN_USE), and one that nothing uses can. Deactivating
 * an item keeps it on the old entries and hides it from new ones.
 */
class EngagementMasterUsageTest extends AbstractEngagementIntegrationTest {

    // A custom follow-up mode used by a follow-up cannot be deleted.
    @Test
    void deleteFollowUpMode_whenAFollowUpUsesIt_isRefused() throws Exception {
        Workspace workspace = createSeededWorkspace("Mode Usage Workspace");
        UUID parentId = newParent(workspace);
        UUID customModeId = createCustomItem(workspace, "FOLLOW_UP_MODE", "Courier visit", "VISIT");
        Map<String, Object> fields = followUpFields(workspace.tenantId(), Instant.now().plus(Duration.ofDays(1)));
        fields.put("modeItemId", customModeId.toString());
        createFollowUp(workspace.adminBearer(), parentId, fields);

        send(deleteRequest(itemUrl("FOLLOW_UP_MODE", customModeId)), workspace.adminBearer(), null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MASTER_ITEM_IN_USE"));
    }

    // A custom communication type used by a conversation cannot be deleted; an unused one can.
    @Test
    void deleteCommunicationType_whenAConversationUsesIt_isRefusedAndAnUnusedOneCanGo() throws Exception {
        Workspace workspace = createSeededWorkspace("Type Usage Workspace");
        UUID parentId = newParent(workspace);
        UUID usedTypeId = createCustomItem(workspace, "COMMUNICATION_TYPE", "Postal letter", "VISIT");
        UUID unusedTypeId = createCustomItem(workspace, "COMMUNICATION_TYPE", "Carrier pigeon", "VISIT");
        Map<String, Object> fields = communicationFields(workspace.tenantId());
        fields.put("typeItemId", usedTypeId.toString());
        send(post(engagementUrl(parentId, "communications")), workspace.adminBearer(), json(fields))
                .andExpect(status().isCreated());

        send(deleteRequest(itemUrl("COMMUNICATION_TYPE", usedTypeId)), workspace.adminBearer(), null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MASTER_ITEM_IN_USE"));
        send(deleteRequest(itemUrl("COMMUNICATION_TYPE", unusedTypeId)), workspace.adminBearer(), null)
                .andExpect(status().isNoContent());
    }

    // A custom outcome is in use when a conversation or a completed follow-up has it.
    @Test
    void deleteCommunicationOutcome_whenAnEntryUsesIt_isRefused() throws Exception {
        Workspace workspace = createSeededWorkspace("Outcome Usage Workspace");
        UUID parentId = newParent(workspace);
        UUID conversationOutcomeId = createCustomItem(workspace, "COMMUNICATION_OUTCOME", "Left voicemail", "NEUTRAL");
        UUID followUpOutcomeId = createCustomItem(workspace, "COMMUNICATION_OUTCOME", "Sent brochure", "POSITIVE");
        Map<String, Object> conversation = communicationFields(workspace.tenantId());
        conversation.put("outcomeItemId", conversationOutcomeId.toString());
        send(post(engagementUrl(parentId, "communications")), workspace.adminBearer(), json(conversation))
                .andExpect(status().isCreated());
        JsonNode followUp = createFollowUp(workspace.adminBearer(), parentId,
                followUpFields(workspace.tenantId(), Instant.now().plus(Duration.ofDays(1))));
        Map<String, Object> completion = new LinkedHashMap<>();
        completion.put("outcomeItemId", followUpOutcomeId.toString());
        completion.put("version", followUp.get("version").asLong());
        send(post(followUpActionUrl(parentId, followUp.get("id").asString(), "complete")), workspace.adminBearer(),
                json(completion)).andExpect(status().isOk());

        for (UUID outcomeId : new UUID[] {conversationOutcomeId, followUpOutcomeId}) {
            send(deleteRequest(itemUrl("COMMUNICATION_OUTCOME", outcomeId)), workspace.adminBearer(), null)
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MASTER_ITEM_IN_USE"));
        }
    }

    // A deactivated mode stays on the old follow-up and cannot be chosen for a new one.
    @Test
    void deactivatedMode_staysOnOldFollowUpsAndIsRefusedForNewOnes() throws Exception {
        Workspace workspace = createSeededWorkspace("Deactivated Mode Workspace");
        UUID parentId = newParent(workspace);
        UUID customModeId = createCustomItem(workspace, "FOLLOW_UP_MODE", "Drone drop", "VISIT");
        Map<String, Object> fields = followUpFields(workspace.tenantId(), Instant.now().plus(Duration.ofDays(1)));
        fields.put("modeItemId", customModeId.toString());
        createFollowUp(workspace.adminBearer(), parentId, fields);
        send(post(itemUrl("FOLLOW_UP_MODE", customModeId) + "/deactivate"), workspace.adminBearer(), null)
                .andExpect(status().isOk());

        send(post(engagementUrl(parentId, "follow-ups")), workspace.adminBearer(), json(fields))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ENGAGEMENT_MASTER_ITEM_INVALID"));
        send(getRequest(engagementUrl(parentId, "follow-ups")), workspace.adminBearer(), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].mode.label").value("Drone drop"))
                .andExpect(jsonPath("$.content[0].mode.active").value(false));
        assertThat(countStoredRows("follow_up", parentId)).isEqualTo(1);
    }

    /**
     * Creates a custom item in a list and returns its id.
     */
    private UUID createCustomItem(Workspace workspace, String typeCode, String label, String category)
            throws Exception {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("label", label);
        fields.put("category", category);
        JsonNode created = readBody(send(post("/api/v1/masters/" + typeCode + "/items"), workspace.adminBearer(),
                json(fields)).andExpect(status().isCreated()).andReturn());
        return idOf(created);
    }

    /**
     * Returns the path of one item of a list.
     */
    private String itemUrl(String typeCode, UUID itemId) {
        return "/api/v1/masters/" + typeCode + "/items/" + itemId;
    }

    /**
     * Builds the body of a conversation: an outbound call that started a moment ago.
     */
    private Map<String, Object> communicationFields(UUID tenantId) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("typeItemId", itemIdOf(tenantId, "COMMUNICATION_TYPE", "CALL").toString());
        fields.put("direction", "OUTBOUND");
        fields.put("subject", "Introduction call");
        fields.put("startedAt", Instant.now().minus(Duration.ofMinutes(5)).toString());
        return fields;
    }
}
