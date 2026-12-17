package com.upcraft.crm.engagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.engagement.support.AbstractEngagementIntegrationTest;

/**
 * Logged conversations: stored with their list items, contacts and follow-up, listed latest first, changed from the
 * version that was loaded, removed softly, and always written to the history without repeating what was typed. The limit
 * per parent is set small for this class.
 */
class CommunicationLogTest extends AbstractEngagementIntegrationTest {

    private static final int CONVERSATION_LIMIT = 3;

    /**
     * Sets the per-parent limit low for this class's application context.
     *
     * @param dynamicPropertyRegistry registry that receives the setting
     */
    @DynamicPropertySource
    static void registerSmallLimit(DynamicPropertyRegistry dynamicPropertyRegistry) {
        dynamicPropertyRegistry.add("crm.engagement.max-communications-per-parent",
                () -> String.valueOf(CONVERSATION_LIMIT));
    }

    // A conversation is stored with its type, outcome, contacts and follow-up, and the history line is written.
    @Test
    void log_whenValid_storesConversationAndHistoryLine() throws Exception {
        Workspace workspace = createSeededWorkspace("Conversation Workspace");
        UUID parentId = newParent(workspace);
        UUID contactId = newContactId(workspace);
        JsonNode followUp = createFollowUp(workspace.adminBearer(), parentId,
                followUpFields(workspace.tenantId(), Instant.now().plus(Duration.ofDays(1))));
        Map<String, Object> fields = communicationFields(workspace.tenantId(), "Introduction call");
        fields.put("outcomeItemId", itemIdOf(workspace.tenantId(), "COMMUNICATION_OUTCOME", "INTERESTED").toString());
        fields.put("contactIds", List.of(contactId.toString()));
        fields.put("followUpId", followUp.get("id").asString());
        fields.put("durationMinutes", 25);

        JsonNode logged = logCommunication(workspace.adminBearer(), parentId, fields);

        assertThat(logged.get("type").get("code").asString()).isEqualTo("CALL");
        assertThat(logged.get("outcome").get("code").asString()).isEqualTo("INTERESTED");
        assertThat(logged.get("direction").asString()).isEqualTo("OUTBOUND");
        assertThat(logged.get("durationMinutes").asInt()).isEqualTo(25);
        assertThat(logged.get("followUpId").asString()).isEqualTo(followUp.get("id").asString());
        assertThat(logged.get("contacts")).hasSize(1);
        assertThat(storedEventTypes(parentId)).isEqualTo("FOLLOW_UP_CREATED,COMMUNICATION_LOGGED");
        assertThat(readSuperuserString("select summary from history_event where event_type = 'COMMUNICATION_LOGGED' "
                + "and parent_id = ?", parentId)).isEqualTo("Conversation logged");
    }

    // The list shows the latest conversation first.
    @Test
    void list_showsLatestConversationFirst() throws Exception {
        Workspace workspace = createSeededWorkspace("Conversation List Workspace");
        UUID parentId = newParent(workspace);
        Map<String, Object> earlier = communicationFields(workspace.tenantId(), "Earlier call");
        earlier.put("startedAt", Instant.now().minus(Duration.ofDays(2)).toString());
        logCommunication(workspace.adminBearer(), parentId, earlier);
        logCommunication(workspace.adminBearer(), parentId, communicationFields(workspace.tenantId(), "Later call"));

        send(getRequest(engagementUrl(parentId, "communications")), workspace.adminBearer(), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].subject").value("Later call"))
                .andExpect(jsonPath("$.content[1].subject").value("Earlier call"));
    }

    // A change from the loaded version is applied; a change from a stale version gets 409.
    @Test
    void update_checksTheVersion() throws Exception {
        Workspace workspace = createSeededWorkspace("Conversation Update Workspace");
        UUID parentId = newParent(workspace);
        JsonNode logged = logCommunication(workspace.adminBearer(), parentId,
                communicationFields(workspace.tenantId(), "First subject"));
        String url = engagementUrl(parentId, "communications") + "/" + logged.get("id").asString();
        long loadedVersion = logged.get("version").asLong();

        send(patchRequest(url), workspace.adminBearer(), json(updateFields(workspace.tenantId(), "Second subject",
                loadedVersion))).andExpect(status().isOk()).andExpect(jsonPath("$.subject").value("Second subject"));
        send(patchRequest(url), workspace.adminBearer(), json(updateFields(workspace.tenantId(), "Third subject",
                loadedVersion))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ENGAGEMENT_VERSION_CONFLICT"));

        assertThat(readSuperuserString("select subject from communication_log where id = ?::uuid",
                logged.get("id").asString())).isEqualTo("Second subject");
        assertThat(storedEventTypes(parentId)).isEqualTo("COMMUNICATION_LOGGED,COMMUNICATION_UPDATED");
    }

    // Removing hides the conversation, keeps the row, and writes the history line.
    @Test
    void remove_softDeletesTheConversationAndWritesHistory() throws Exception {
        Workspace workspace = createSeededWorkspace("Conversation Remove Workspace");
        UUID parentId = newParent(workspace);
        JsonNode logged = logCommunication(workspace.adminBearer(), parentId,
                communicationFields(workspace.tenantId(), "To be removed"));

        send(deleteRequest(engagementUrl(parentId, "communications") + "/" + logged.get("id").asString()),
                workspace.adminBearer(), null).andExpect(status().isNoContent());

        send(getRequest(engagementUrl(parentId, "communications")), workspace.adminBearer(), null)
                .andExpect(jsonPath("$.totalElements").value(0));
        assertThat(readSuperuserString("select status::text || '|' || (deleted_at is not null)::text "
                + "from communication_log where id = ?::uuid", logged.get("id").asString())).isEqualTo("9|true");
        assertThat(storedEventTypes(parentId)).isEqualTo("COMMUNICATION_LOGGED,COMMUNICATION_REMOVED");
    }

    // EN-2: a follow-up of another parent cannot be named; a conversation of another parent is not found.
    @Test
    void crossParentIds_areNotFound() throws Exception {
        Workspace workspace = createSeededWorkspace("Conversation Path Workspace");
        UUID parentA = newParent(workspace);
        UUID parentB = newParent(workspace);
        JsonNode followUpOfA = createFollowUp(workspace.adminBearer(), parentA,
                followUpFields(workspace.tenantId(), Instant.now().plus(Duration.ofDays(1))));
        JsonNode conversationOfA = logCommunication(workspace.adminBearer(), parentA,
                communicationFields(workspace.tenantId(), "Call on A"));
        Map<String, Object> namesFollowUpOfA = communicationFields(workspace.tenantId(), "Call on B");
        namesFollowUpOfA.put("followUpId", followUpOfA.get("id").asString());

        send(post(engagementUrl(parentB, "communications")), workspace.adminBearer(), json(namesFollowUpOfA))
                .andExpect(status().isNotFound());
        send(deleteRequest(engagementUrl(parentB, "communications") + "/" + conversationOfA.get("id").asString()),
                workspace.adminBearer(), null).andExpect(status().isNotFound());
        send(patchRequest(engagementUrl(parentB, "communications") + "/" + conversationOfA.get("id").asString()),
                workspace.adminBearer(), json(updateFields(workspace.tenantId(), "Moved", 0)))
                .andExpect(status().isNotFound());

        assertThat(countStoredRows("communication_log", parentB)).isZero();
    }

    // The fourth conversation of a parent is refused when the limit is three.
    @Test
    void log_whenLimitIsReached_returns409() throws Exception {
        Workspace workspace = createSeededWorkspace("Conversation Limit Workspace");
        UUID parentId = newParent(workspace);
        for (int conversationNumber = 1; conversationNumber <= CONVERSATION_LIMIT; conversationNumber++) {
            logCommunication(workspace.adminBearer(), parentId,
                    communicationFields(workspace.tenantId(), "Call " + conversationNumber));
        }

        send(post(engagementUrl(parentId, "communications")), workspace.adminBearer(),
                json(communicationFields(workspace.tenantId(), "One too many"))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ENGAGEMENT_LIMIT_REACHED"));
    }

    // A blank subject, a duration over a day and a missing direction are refused with 400.
    @Test
    void log_whenFieldsAreNotUsable_returns400() throws Exception {
        Workspace workspace = createSeededWorkspace("Conversation Validation Workspace");
        UUID parentId = newParent(workspace);
        Map<String, Object> blankSubject = communicationFields(workspace.tenantId(), "   ");
        Map<String, Object> tooLong = communicationFields(workspace.tenantId(), "Marathon call");
        tooLong.put("durationMinutes", 1441);
        Map<String, Object> noDirection = communicationFields(workspace.tenantId(), "No direction");
        noDirection.remove("direction");

        for (Map<String, Object> unusable : List.of(blankSubject, tooLong, noDirection)) {
            send(post(engagementUrl(parentId, "communications")), workspace.adminBearer(), json(unusable))
                    .andExpect(status().isBadRequest());
        }

        assertThat(countStoredRows("communication_log", parentId)).isZero();
    }

    /**
     * Builds the body of a conversation: an outbound call that started a moment ago.
     */
    private Map<String, Object> communicationFields(UUID tenantId, String subject) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("typeItemId", itemIdOf(tenantId, "COMMUNICATION_TYPE", "CALL").toString());
        fields.put("direction", "OUTBOUND");
        fields.put("subject", subject);
        fields.put("startedAt", Instant.now().minus(Duration.ofMinutes(5)).toString());
        return fields;
    }

    /**
     * Builds the body of a change to a conversation.
     */
    private Map<String, Object> updateFields(UUID tenantId, String subject, long version) {
        Map<String, Object> fields = communicationFields(tenantId, subject);
        fields.put("version", version);
        return fields;
    }

    /**
     * Logs a conversation through the endpoint and expects it to be created.
     */
    private JsonNode logCommunication(String bearer, UUID parentId, Map<String, Object> fields) throws Exception {
        return readBody(send(post(engagementUrl(parentId, "communications")), bearer, json(fields))
                .andExpect(status().isCreated()).andReturn());
    }
}
