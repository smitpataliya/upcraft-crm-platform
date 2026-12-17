package com.upcraft.crm.engagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.engagement.support.AbstractEngagementIntegrationTest;

/**
 * EN-5: a follow-up or conversation can involve only contacts of its own workspace, and only list items of the right
 * list. A contact of another workspace, an id that does not exist, and an item of another list or workspace are all
 * refused with 400 and nothing is stored. The database refuses the same mistakes by itself (composite foreign keys).
 */
class EngagementContactReferenceTest extends AbstractEngagementIntegrationTest {

    private static final Duration ONE_DAY = Duration.ofDays(1);
    private static final String FOREIGN_KEY_MESSAGE = "foreign key constraint";

    // EN-5: contacts of this workspace are linked and shown by name; one of another workspace refuses the request.
    @Test
    void createFollowUp_withContactOfAnotherWorkspaceOrUnknownId_returns400AndStoresNothing() throws Exception {
        Workspace workspace = createSeededWorkspace("Contact Check Workspace");
        Workspace otherWorkspace = createSeededWorkspace("Foreign Contact Workspace");
        UUID parentId = newParent(workspace);
        UUID ownContact = newContactId(workspace);
        UUID foreignContact = newContactId(otherWorkspace);

        Map<String, Object> valid = followUpFields(workspace.tenantId(), Instant.now().plus(ONE_DAY));
        valid.put("contactIds", List.of(ownContact.toString()));
        JsonNode created = createFollowUp(workspace.adminBearer(), parentId, valid);
        assertThat(created.get("contacts")).hasSize(1);
        assertThat(created.get("contacts").get(0).get("fullName").asString()).startsWith("Contact ");

        for (UUID refused : List.of(foreignContact, UUID.randomUUID())) {
            Map<String, Object> invalid = followUpFields(workspace.tenantId(), Instant.now().plus(ONE_DAY));
            invalid.put("contactIds", List.of(ownContact.toString(), refused.toString()));
            send(post(engagementUrl(parentId, "follow-ups")), workspace.adminBearer(), json(invalid))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("ENGAGEMENT_CONTACT_INVALID"));
        }

        assertThat(countStoredRows("follow_up", parentId)).isEqualTo(1);
        assertThat(countStoredRows("history_event", parentId)).isEqualTo(1);
    }

    // The same rule holds for a logged conversation.
    @Test
    void logCommunication_withContactOfAnotherWorkspace_returns400AndStoresNothing() throws Exception {
        Workspace workspace = createSeededWorkspace("Conversation Contact Workspace");
        Workspace otherWorkspace = createSeededWorkspace("Conversation Foreign Workspace");
        UUID parentId = newParent(workspace);
        Map<String, Object> fields = communicationFields(workspace.tenantId());
        fields.put("contactIds", List.of(newContactId(otherWorkspace).toString()));

        send(post(engagementUrl(parentId, "communications")), workspace.adminBearer(), json(fields))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ENGAGEMENT_CONTACT_INVALID"));

        assertThat(countStoredRows("communication_log", parentId)).isZero();
    }

    // A list item of another workspace, of another list, or an unknown id is refused with 400.
    @Test
    void createFollowUp_withUnusableModeItem_returns400() throws Exception {
        Workspace workspace = createSeededWorkspace("Mode Check Workspace");
        Workspace otherWorkspace = createSeededWorkspace("Foreign Mode Workspace");
        UUID parentId = newParent(workspace);
        List<UUID> unusableItems = List.of(itemIdOf(otherWorkspace.tenantId(), "FOLLOW_UP_MODE", "CALL"),
                itemIdOf(workspace.tenantId(), "COMMUNICATION_TYPE", "CALL"), UUID.randomUUID());

        for (UUID unusableItem : unusableItems) {
            Map<String, Object> fields = followUpFields(workspace.tenantId(), Instant.now().plus(ONE_DAY));
            fields.put("modeItemId", unusableItem.toString());
            send(post(engagementUrl(parentId, "follow-ups")), workspace.adminBearer(), json(fields))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("ENGAGEMENT_MASTER_ITEM_INVALID"));
        }

        assertThat(countStoredRows("follow_up", parentId)).isZero();
    }

    // An assignee who is not an active member of this workspace is refused with 400.
    @Test
    void createFollowUp_withAssigneeOfAnotherWorkspace_returns400() throws Exception {
        Workspace workspace = createSeededWorkspace("Assignee Check Workspace");
        Workspace otherWorkspace = createSeededWorkspace("Foreign Assignee Workspace");
        UUID parentId = newParent(workspace);
        Map<String, Object> fields = followUpFields(workspace.tenantId(), Instant.now().plus(ONE_DAY));
        fields.put("assigneeUserId", newMemberUserId(otherWorkspace.tenantId()).toString());

        send(post(engagementUrl(parentId, "follow-ups")), workspace.adminBearer(), json(fields))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ENGAGEMENT_ASSIGNEE_INVALID"));
    }

    // The database refuses a link to a contact of another workspace and a mode of another list, whatever the code does.
    @Test
    void database_refusesForeignContactsAndItemsOfAnotherList() throws Exception {
        Workspace workspace = createSeededWorkspace("Database Check Workspace");
        Workspace otherWorkspace = createSeededWorkspace("Database Foreign Workspace");
        UUID parentId = newParent(workspace);
        JsonNode followUp = createFollowUp(workspace.adminBearer(), parentId,
                followUpFields(workspace.tenantId(), Instant.now().plus(ONE_DAY)));
        UUID foreignContact = newContactId(otherWorkspace);
        UUID communicationTypeItem = itemIdOf(workspace.tenantId(), "COMMUNICATION_TYPE", "CALL");

        assertThatThrownBy(() -> executeSuperuserUpdate(
                "insert into follow_up_contact (id, tenant_id, follow_up_id, contact_id) values (?, ?, ?::uuid, ?)",
                UUID.randomUUID(), workspace.tenantId(), followUp.get("id").asString(), foreignContact))
                .hasStackTraceContaining(FOREIGN_KEY_MESSAGE);
        assertThatThrownBy(() -> executeSuperuserUpdate(
                "update follow_up set mode_item_id = ? where id = ?::uuid", communicationTypeItem,
                followUp.get("id").asString())).hasStackTraceContaining(FOREIGN_KEY_MESSAGE);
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
