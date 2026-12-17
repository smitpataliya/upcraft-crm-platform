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
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.engagement.support.AbstractEngagementIntegrationTest;

/**
 * EN-3 and EN-4: the life of a follow-up. "Overdue" is worked out when read and never stored. Completing records who,
 * when and the outcome. Rescheduling replaces the follow-up with a new one; cancelling closes it. A change from an
 * outdated version, or of a follow-up that is no longer open, is refused with 409. Every change writes a history line.
 */
class FollowUpLifecycleTest extends AbstractEngagementIntegrationTest {

    private static final Duration ONE_DAY = Duration.ofDays(1);

    // EN-3: a past SCHEDULED follow-up is reported overdue, a future one is not, and the database stores no such flag.
    @Test
    void read_whenScheduledTimeHasPassed_reportsOverdueWithoutAStoredFlag() throws Exception {
        Workspace workspace = createSeededWorkspace("Overdue Workspace");
        UUID parentId = newParent(workspace);

        JsonNode pastFollowUp = createFollowUp(workspace.adminBearer(), parentId,
                followUpFields(workspace.tenantId(), Instant.now().minus(ONE_DAY)));
        JsonNode futureFollowUp = createFollowUp(workspace.adminBearer(), parentId,
                followUpFields(workspace.tenantId(), Instant.now().plus(ONE_DAY)));

        assertThat(pastFollowUp.get("overdue").asBoolean()).isTrue();
        assertThat(futureFollowUp.get("overdue").asBoolean()).isFalse();
        assertThat(pastFollowUp.get("followUpStatus").asString()).isEqualTo("SCHEDULED");
        assertThat(pastFollowUp.get("mode").get("code").asString()).isEqualTo("CALL");
        assertThat(readSuperuserString("select count(*)::text from information_schema.columns "
                + "where table_name = 'follow_up' and column_name like '%overdue%'")).isEqualTo("0");
        assertThat(storedEventTypes(parentId)).isEqualTo("FOLLOW_UP_CREATED,FOLLOW_UP_CREATED");
    }

    // EN-3: completing with an outcome records who, when and the outcome, ends "overdue", and writes the history line.
    @Test
    void complete_withOutcome_recordsWhoWhenAndHowAndWritesHistory() throws Exception {
        Workspace workspace = createSeededWorkspace("Complete Workspace");
        UUID parentId = newParent(workspace);
        JsonNode overdueFollowUp = createFollowUp(workspace.adminBearer(), parentId,
                followUpFields(workspace.tenantId(), Instant.now().minus(ONE_DAY)));
        UUID outcomeItemId = itemIdOf(workspace.tenantId(), "COMMUNICATION_OUTCOME", "CONNECTED");

        JsonNode completed = readBody(send(post(followUpActionUrl(parentId, overdueFollowUp.get("id").asString(),
                "complete")), workspace.adminBearer(), json(completionFields(outcomeItemId,
                        overdueFollowUp.get("version").asLong()))).andExpect(status().isOk()).andReturn());

        assertThat(completed.get("followUpStatus").asString()).isEqualTo("COMPLETED");
        assertThat(completed.get("overdue").asBoolean()).isFalse();
        assertThat(completed.get("outcome").get("code").asString()).isEqualTo("CONNECTED");
        assertThat(completed.get("completedAt").asString()).isNotBlank();
        assertThat(completed.get("completedByUserId").asString())
                .isEqualTo(overdueFollowUp.get("assigneeUserId").asString());
        assertThat(completed.get("version").asLong()).isGreaterThan(overdueFollowUp.get("version").asLong());
        assertThat(storedEventTypes(parentId)).isEqualTo("FOLLOW_UP_CREATED,FOLLOW_UP_COMPLETED");
    }

    // Completing needs an outcome from the right list that is active; nothing is changed when it is refused.
    @Test
    void complete_whenOutcomeIsMissingOfAnotherListOrInactive_returns400AndChangesNothing() throws Exception {
        Workspace workspace = createSeededWorkspace("Bad Outcome Workspace");
        UUID parentId = newParent(workspace);
        JsonNode followUp = createFollowUp(workspace.adminBearer(), parentId,
                followUpFields(workspace.tenantId(), Instant.now().plus(ONE_DAY)));
        String url = followUpActionUrl(parentId, followUp.get("id").asString(), "complete");
        long version = followUp.get("version").asLong();
        UUID modeItemId = itemIdOf(workspace.tenantId(), "FOLLOW_UP_MODE", "CALL");
        UUID inactiveOutcomeId = itemIdOf(workspace.tenantId(), "COMMUNICATION_OUTCOME", "NO_RESPONSE");
        executeSuperuserUpdate("update master_item set is_active = false where id = ?", inactiveOutcomeId);

        Map<String, Object> withoutOutcome = new LinkedHashMap<>();
        withoutOutcome.put("version", version);
        send(post(url), workspace.adminBearer(), json(withoutOutcome)).andExpect(status().isBadRequest());
        send(post(url), workspace.adminBearer(), json(completionFields(modeItemId, version)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ENGAGEMENT_MASTER_ITEM_INVALID"));
        send(post(url), workspace.adminBearer(), json(completionFields(inactiveOutcomeId, version)))
                .andExpect(status().isBadRequest());

        assertThat(readSuperuserString("select follow_up_status from follow_up where id = ?::uuid",
                followUp.get("id").asString())).isEqualTo("SCHEDULED");
        assertThat(storedEventTypes(parentId)).isEqualTo("FOLLOW_UP_CREATED");
    }

    // EN-4: rescheduling ends the old follow-up (RESCHEDULED), schedules a new one that points back, keeps the contacts.
    @Test
    void reschedule_replacesTheFollowUpAndKeepsItsContacts() throws Exception {
        Workspace workspace = createSeededWorkspace("Reschedule Workspace");
        UUID parentId = newParent(workspace);
        UUID contactId = newContactId(workspace);
        Map<String, Object> fields = followUpFields(workspace.tenantId(), Instant.now().plus(ONE_DAY));
        fields.put("contactIds", List.of(contactId.toString()));
        JsonNode original = createFollowUp(workspace.adminBearer(), parentId, fields);
        Instant newTime = Instant.now().plus(ONE_DAY.multipliedBy(5));

        JsonNode replacement = readBody(send(post(followUpActionUrl(parentId, original.get("id").asString(),
                "reschedule")), workspace.adminBearer(), json(rescheduleFields(newTime,
                        original.get("version").asLong()))).andExpect(status().isOk()).andReturn());

        assertThat(replacement.get("id").asString()).isNotEqualTo(original.get("id").asString());
        assertThat(replacement.get("followUpStatus").asString()).isEqualTo("SCHEDULED");
        assertThat(replacement.get("previousFollowUpId").asString()).isEqualTo(original.get("id").asString());
        assertThat(Instant.parse(replacement.get("scheduledAt").asString())).isEqualTo(newTime);
        assertThat(replacement.get("contacts")).hasSize(1);
        assertThat(replacement.get("contacts").get(0).get("id").asString()).isEqualTo(contactId.toString());
        assertThat(readSuperuserString("select follow_up_status from follow_up where id = ?::uuid",
                original.get("id").asString())).isEqualTo("RESCHEDULED");
        assertThat(storedEventTypes(parentId)).isEqualTo("FOLLOW_UP_CREATED,FOLLOW_UP_RESCHEDULED");
    }

    // Cancelling closes the follow-up and writes the history line.
    @Test
    void cancel_closesTheFollowUpAndWritesHistory() throws Exception {
        Workspace workspace = createSeededWorkspace("Cancel Workspace");
        UUID parentId = newParent(workspace);
        JsonNode followUp = createFollowUp(workspace.adminBearer(), parentId,
                followUpFields(workspace.tenantId(), Instant.now().minus(ONE_DAY)));

        JsonNode cancelled = readBody(send(post(followUpActionUrl(parentId, followUp.get("id").asString(),
                "cancel")), workspace.adminBearer(), json(versionOnly(followUp.get("version").asLong())))
                .andExpect(status().isOk()).andReturn());

        assertThat(cancelled.get("followUpStatus").asString()).isEqualTo("CANCELLED");
        assertThat(cancelled.get("overdue").asBoolean()).isFalse();
        assertThat(storedEventTypes(parentId)).isEqualTo("FOLLOW_UP_CREATED,FOLLOW_UP_CANCELLED");
    }

    // EN-4: a second change from the version that was loaded before the first change is refused with 409.
    @Test
    void change_fromAStaleVersion_returns409AndChangesNothing() throws Exception {
        Workspace workspace = createSeededWorkspace("Stale Version Workspace");
        UUID parentId = newParent(workspace);
        JsonNode followUp = createFollowUp(workspace.adminBearer(), parentId,
                followUpFields(workspace.tenantId(), Instant.now().plus(ONE_DAY)));
        long loadedVersion = followUp.get("version").asLong();
        Map<String, Object> change = updateFields(workspace.tenantId(), "Renamed once", loadedVersion);
        send(patchRequest(engagementUrl(parentId, "follow-ups") + "/" + followUp.get("id").asString()),
                workspace.adminBearer(), json(change)).andExpect(status().isOk())
                .andExpect(jsonPath("$.subject").value("Renamed once"));

        send(post(followUpActionUrl(parentId, followUp.get("id").asString(), "cancel")), workspace.adminBearer(),
                json(versionOnly(loadedVersion))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ENGAGEMENT_VERSION_CONFLICT"));
        send(patchRequest(engagementUrl(parentId, "follow-ups") + "/" + followUp.get("id").asString()),
                workspace.adminBearer(), json(updateFields(workspace.tenantId(), "Renamed twice", loadedVersion)))
                .andExpect(status().isConflict());

        assertThat(readSuperuserString("select follow_up_status || '|' || subject from follow_up where id = ?::uuid",
                followUp.get("id").asString())).isEqualTo("SCHEDULED|Renamed once");
    }

    // A follow-up that is already completed, cancelled or rescheduled accepts no further change.
    @Test
    void change_whenFollowUpIsNotOpen_returns409() throws Exception {
        Workspace workspace = createSeededWorkspace("Not Open Workspace");
        UUID parentId = newParent(workspace);
        JsonNode followUp = createFollowUp(workspace.adminBearer(), parentId,
                followUpFields(workspace.tenantId(), Instant.now().plus(ONE_DAY)));
        JsonNode cancelled = readBody(send(post(followUpActionUrl(parentId, followUp.get("id").asString(),
                "cancel")), workspace.adminBearer(), json(versionOnly(followUp.get("version").asLong())))
                .andExpect(status().isOk()).andReturn());
        long currentVersion = cancelled.get("version").asLong();
        UUID outcomeItemId = itemIdOf(workspace.tenantId(), "COMMUNICATION_OUTCOME", "CONNECTED");

        send(post(followUpActionUrl(parentId, followUp.get("id").asString(), "complete")), workspace.adminBearer(),
                json(completionFields(outcomeItemId, currentVersion))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ENGAGEMENT_FOLLOW_UP_NOT_OPEN"));
        send(post(followUpActionUrl(parentId, followUp.get("id").asString(), "reschedule")),
                workspace.adminBearer(), json(rescheduleFields(Instant.now().plus(ONE_DAY), currentVersion)))
                .andExpect(status().isConflict());
    }

    // Two requests that complete the same follow-up at the same moment: one wins, the other gets 409.
    @Test
    void complete_whenTwoRequestsRaceOnTheSameVersion_exactlyOneSucceeds() throws Exception {
        Workspace workspace = createSeededWorkspace("Race Workspace");
        UUID parentId = newParent(workspace);
        JsonNode followUp = createFollowUp(workspace.adminBearer(), parentId,
                followUpFields(workspace.tenantId(), Instant.now().minus(ONE_DAY)));
        String body = json(completionFields(itemIdOf(workspace.tenantId(), "COMMUNICATION_OUTCOME", "CONNECTED"),
                followUp.get("version").asLong()));
        Callable<Integer> completeRequest = () -> statusOf(post(followUpActionUrl(parentId,
                followUp.get("id").asString(), "complete")), workspace.adminBearer(), body);

        List<Integer> statuses = runInParallel(List.of(completeRequest, completeRequest));

        assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        assertThat(storedEventTypes(parentId)).isEqualTo("FOLLOW_UP_CREATED,FOLLOW_UP_COMPLETED");
    }

    // Changing an open follow-up changes its fields and replaces its contacts; the history says it was changed.
    @Test
    void update_changesFieldsAndReplacesContacts() throws Exception {
        Workspace workspace = createSeededWorkspace("Update Workspace");
        UUID parentId = newParent(workspace);
        UUID firstContact = newContactId(workspace);
        UUID secondContact = newContactId(workspace);
        Map<String, Object> fields = followUpFields(workspace.tenantId(), Instant.now().plus(ONE_DAY));
        fields.put("contactIds", List.of(firstContact.toString()));
        JsonNode followUp = createFollowUp(workspace.adminBearer(), parentId, fields);
        Map<String, Object> change = updateFields(workspace.tenantId(), "Call about the revised offer",
                followUp.get("version").asLong());
        change.put("contactIds", List.of(secondContact.toString()));

        JsonNode changed = readBody(send(patchRequest(engagementUrl(parentId, "follow-ups") + "/"
                + followUp.get("id").asString()), workspace.adminBearer(), json(change))
                .andExpect(status().isOk()).andReturn());

        assertThat(changed.get("subject").asString()).isEqualTo("Call about the revised offer");
        assertThat(changed.get("contacts")).hasSize(1);
        assertThat(changed.get("contacts").get(0).get("id").asString()).isEqualTo(secondContact.toString());
        assertThat(storedEventTypes(parentId)).isEqualTo("FOLLOW_UP_CREATED,FOLLOW_UP_UPDATED");
    }

    // A follow-up of a closed parent cannot be created or changed.
    @Test
    void write_whenParentIsClosed_returns409() throws Exception {
        Workspace workspace = createSeededWorkspace("Closed Follow-up Workspace");
        UUID parentId = newParent(workspace);
        JsonNode followUp = createFollowUp(workspace.adminBearer(), parentId,
                followUpFields(workspace.tenantId(), Instant.now().plus(ONE_DAY)));
        testParentLookup.closeParent(parentId);

        send(post(engagementUrl(parentId, "follow-ups")), workspace.adminBearer(),
                json(followUpFields(workspace.tenantId(), Instant.now().plus(ONE_DAY))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ENGAGEMENT_PARENT_CLOSED"));
        send(post(followUpActionUrl(parentId, followUp.get("id").asString(), "cancel")), workspace.adminBearer(),
                json(versionOnly(followUp.get("version").asLong()))).andExpect(status().isConflict());
        send(getRequest(engagementUrl(parentId, "follow-ups")), workspace.adminBearer(), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }

    /**
     * Builds the body of a completion.
     */
    private Map<String, Object> completionFields(UUID outcomeItemId, long version) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("outcomeItemId", outcomeItemId.toString());
        fields.put("completionNote", "Spoke to the buyer");
        fields.put("version", version);
        return fields;
    }

    /**
     * Builds the body of a reschedule.
     */
    private Map<String, Object> rescheduleFields(Instant newTime, long version) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("scheduledAt", newTime.toString());
        fields.put("version", version);
        return fields;
    }

    /**
     * Builds a body that holds only the version.
     */
    private Map<String, Object> versionOnly(long version) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("version", version);
        return fields;
    }

    /**
     * Builds the body of a change that keeps the mode and names the creator as assignee.
     */
    private Map<String, Object> updateFields(UUID tenantId, String subject, long version) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("subject", subject);
        fields.put("modeItemId", itemIdOf(tenantId, "FOLLOW_UP_MODE", "CALL").toString());
        fields.put("assigneeUserId", readSuperuserString("select assignee_user_id::text from follow_up "
                + "where tenant_id = ? order by created_at limit 1", tenantId));
        fields.put("version", version);
        return fields;
    }
}
