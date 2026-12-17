package com.upcraft.crm.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

import com.upcraft.crm.inquiry.support.AbstractInquiryIntegrationTest;

/**
 * IQ-3: the status flow. Assigning moves NEW to ASSIGNED; a manual change moves to a status of the ACTIVE group; closing
 * moves to CLOSED with a reason. A closed inquiry refuses a status change, a second close and every new note,
 * assignment, follow-up and conversation. CONVERTED and the other groups cannot be chosen by hand.
 */
class InquiryStatusFlowTest extends AbstractInquiryIntegrationTest {

    // Assigning a person moves a new inquiry to ASSIGNED and writes both history lines; a second person changes nothing.
    @Test
    void assignInquiry_whenNew_movesToAssignedOnceAndWritesHistory() throws Exception {
        Workspace workspace = createSeededWorkspace("Assign Flow Workspace");
        JsonNode createdInquiry = newInquiry(workspace);
        UUID inquiryId = idOf(createdInquiry);

        JsonNode assignedInquiry = assignInquiry(workspace.adminBearer(), inquiryId,
                newMemberUserId(workspace.tenantId()));

        assertThat(assignedInquiry.get("status").get("code").asString()).isEqualTo("ASSIGNED");
        assertThat(assignedInquiry.get("version").asLong()).isGreaterThan(createdInquiry.get("version").asLong());
        assertThat(storedEventTypes(inquiryId)).isEqualTo("INQUIRY_CREATED,ASSIGNEE_ADDED,INQUIRY_STATUS_CHANGED");
        JsonNode afterSecondPerson = assignInquiry(workspace.adminBearer(), inquiryId,
                newMemberUserId(workspace.tenantId()));
        assertThat(afterSecondPerson.get("status").get("code").asString()).isEqualTo("ASSIGNED");
        assertThat(afterSecondPerson.get("version").asLong()).isEqualTo(assignedInquiry.get("version").asLong());
        assertThat(countStoredRows("assignment", inquiryId)).isEqualTo(2);
    }

    // The same person twice gets the engine's answer (409) and nothing more is stored.
    @Test
    void assignInquiry_samePersonTwice_answers409AndStoresOneAssignment() throws Exception {
        Workspace workspace = createSeededWorkspace("Assign Twice Workspace");
        UUID inquiryId = idOf(newInquiry(workspace));
        UUID personId = newMemberUserId(workspace.tenantId());
        assignInquiry(workspace.adminBearer(), inquiryId, personId);

        send(post(inquiryUrl(inquiryId, "assign")), workspace.adminBearer(),
                json(Map.of("assigneeUserId", personId.toString()))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ENGAGEMENT_ASSIGNEE_ALREADY_ASSIGNED"));

        assertThat(countStoredRows("assignment", inquiryId)).isEqualTo(1);
    }

    // A person who is not a member of the workspace cannot be assigned, and the status does not move.
    @Test
    void assignInquiry_withAPersonOutsideTheWorkspace_answers400AndKeepsTheStatus() throws Exception {
        Workspace workspace = createSeededWorkspace("Assign Outsider Workspace");
        JsonNode createdInquiry = newInquiry(workspace);

        send(post(inquiryUrl(idOf(createdInquiry), "assign")), workspace.adminBearer(),
                json(Map.of("assigneeUserId", UUID.randomUUID().toString()))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ENGAGEMENT_ASSIGNEE_INVALID"));

        JsonNode storedInquiry = readBody(send(getRequest(inquiryUrl(idOf(createdInquiry), "")),
                workspace.adminBearer(), null).andExpect(status().isOk()).andReturn());
        assertThat(storedInquiry.get("status").get("code").asString()).isEqualTo("NEW");
    }

    // A status of the ACTIVE group (a custom one too) can be chosen by hand; the same status twice changes nothing.
    @Test
    void changeStatus_toAStatusOfTheActiveGroup_movesTheInquiryAndWritesHistory() throws Exception {
        Workspace workspace = createSeededWorkspace("Change Status Workspace");
        JsonNode createdInquiry = newInquiry(workspace);
        UUID inquiryId = idOf(createdInquiry);
        UUID waitingStatusId = createStatus(workspace, "Waiting for customer", "ACTIVE");

        JsonNode changedInquiry = changeStatus(workspace, inquiryId, waitingStatusId,
                createdInquiry.get("version").asLong(), 200);

        assertThat(changedInquiry.get("status").get("label").asString()).isEqualTo("Waiting for customer");
        assertThat(changedInquiry.get("status").get("category").asString()).isEqualTo("ACTIVE");
        assertThat(storedEventTypes(inquiryId)).isEqualTo("INQUIRY_CREATED,INQUIRY_STATUS_CHANGED");
        JsonNode unchangedInquiry = changeStatus(workspace, inquiryId, waitingStatusId,
                changedInquiry.get("version").asLong(), 200);
        assertThat(unchangedInquiry.get("version").asLong()).isEqualTo(changedInquiry.get("version").asLong());
        assertThat(storedEventTypes(inquiryId)).isEqualTo("INQUIRY_CREATED,INQUIRY_STATUS_CHANGED");
    }

    // NEW (OPEN), CONVERTED, CLOSED and an unknown item cannot be chosen by hand.
    @Test
    void changeStatus_toAStatusOutsideTheActiveGroup_answers400() throws Exception {
        Workspace workspace = createSeededWorkspace("Refused Status Workspace");
        JsonNode createdInquiry = newInquiry(workspace);
        UUID inquiryId = idOf(createdInquiry);
        long version = createdInquiry.get("version").asLong();

        for (String statusCode : new String[] {"NEW", "CONVERTED", "CLOSED"}) {
            UUID statusId = itemIdOf(workspace.tenantId(), STATUS_LIST, statusCode);
            send(post(inquiryUrl(inquiryId, "status")), workspace.adminBearer(),
                    json(statusBody(statusId, version))).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INQUIRY_STATUS_NOT_ALLOWED"));
        }
        send(post(inquiryUrl(inquiryId, "status")), workspace.adminBearer(),
                json(statusBody(UUID.randomUUID(), version))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INQUIRY_MASTER_ITEM_INVALID"));
        assertThat(storedEventTypes(inquiryId)).isEqualTo("INQUIRY_CREATED");
    }

    // A stale version gets 409 and changes nothing.
    @Test
    void changeStatus_withAStaleVersion_answers409() throws Exception {
        Workspace workspace = createSeededWorkspace("Stale Status Workspace");
        JsonNode createdInquiry = newInquiry(workspace);
        UUID inquiryId = idOf(createdInquiry);
        UUID inProgressId = itemIdOf(workspace.tenantId(), STATUS_LIST, "IN_PROGRESS");

        send(post(inquiryUrl(inquiryId, "status")), workspace.adminBearer(),
                json(statusBody(inProgressId, createdInquiry.get("version").asLong() + 5)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INQUIRY_VERSION_CONFLICT"));

        assertThat(storedEventTypes(inquiryId)).isEqualTo("INQUIRY_CREATED");
    }

    // Closing stores the reason, the time and the person, moves to CLOSED and writes the history line.
    @Test
    void closeInquiry_withAReason_storesTheClosureAndWritesHistory() throws Exception {
        Workspace workspace = createSeededWorkspace("Close Flow Workspace");
        JsonNode createdInquiry = newInquiry(workspace);
        UUID inquiryId = idOf(createdInquiry);

        JsonNode closedInquiry = closeInquiry(workspace, inquiryId, "Spam from a reseller",
                createdInquiry.get("version").asLong(), 200);

        assertThat(closedInquiry.get("status").get("code").asString()).isEqualTo("CLOSED");
        assertThat(closedInquiry.get("status").get("category").asString()).isEqualTo("CLOSED");
        assertThat(closedInquiry.get("closedReason").asString()).isEqualTo("Spam from a reseller");
        assertThat(closedInquiry.get("closedAt").asString()).isNotBlank();
        assertThat(closedInquiry.get("closedByUserId").asString()).isNotBlank();
        assertThat(storedEventTypes(inquiryId)).isEqualTo("INQUIRY_CREATED,INQUIRY_CLOSED");
        assertThat(countAuditEntries(inquiryId)).isEqualTo(2);
    }

    // A close without a reason or with a blank one is refused.
    @Test
    void closeInquiry_withoutAReason_answers400AndKeepsTheInquiryOpen() throws Exception {
        Workspace workspace = createSeededWorkspace("Close Reason Workspace");
        JsonNode createdInquiry = newInquiry(workspace);
        UUID inquiryId = idOf(createdInquiry);
        long version = createdInquiry.get("version").asLong();

        closeInquiry(workspace, inquiryId, "   ", version, 400);
        send(post(inquiryUrl(inquiryId, "close")), workspace.adminBearer(), json(Map.of("version", version)))
                .andExpect(status().isBadRequest());
        closeInquiry(workspace, inquiryId, "x".repeat(501), version, 400);

        assertThat(storedEventTypes(inquiryId)).isEqualTo("INQUIRY_CREATED");
    }

    // A closed inquiry is final: no status change, no second close, no edit, and no new engagement item.
    @Test
    void closedInquiry_refusesEveryChangeAndEveryNewEngagementItem() throws Exception {
        Workspace workspace = createSeededWorkspace("Closed Final Workspace");
        JsonNode createdInquiry = newInquiry(workspace);
        UUID inquiryId = idOf(createdInquiry);
        JsonNode closedInquiry = closeInquiry(workspace, inquiryId, "Duplicate of another request",
                createdInquiry.get("version").asLong(), 200);
        long closedVersion = closedInquiry.get("version").asLong();
        UUID activeStatusId = itemIdOf(workspace.tenantId(), STATUS_LIST, "IN_PROGRESS");
        Map<String, Object> editFields = new LinkedHashMap<>();
        editFields.put("queryTypeItemId", itemIdOf(workspace.tenantId(), QUERY_TYPE_LIST, "PRICING").toString());
        editFields.put("companyName", "Changed Co");
        editFields.put("version", closedVersion);

        changeStatus(workspace, inquiryId, activeStatusId, closedVersion, 409);
        closeInquiry(workspace, inquiryId, "Again", closedVersion, 409);
        send(patch(inquiryUrl(inquiryId, "")), workspace.adminBearer(), json(editFields))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INQUIRY_CLOSED"));
        send(post(inquiryUrl(inquiryId, "assign")), workspace.adminBearer(),
                json(Map.of("assigneeUserId", newMemberUserId(workspace.tenantId()).toString())))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ENGAGEMENT_PARENT_CLOSED"));
        send(post(inquiryUrl(inquiryId, "notes")), workspace.adminBearer(), json(Map.of("body", "Late note")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ENGAGEMENT_PARENT_CLOSED"));
        send(post(inquiryUrl(inquiryId, "follow-ups")), workspace.adminBearer(),
                json(followUpFields(workspace.tenantId()))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ENGAGEMENT_PARENT_CLOSED"));
        send(post(inquiryUrl(inquiryId, "communications")), workspace.adminBearer(),
                json(communicationFields(workspace.tenantId()))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ENGAGEMENT_PARENT_CLOSED"));

        assertThat(storedEventTypes(inquiryId)).isEqualTo("INQUIRY_CREATED,INQUIRY_CLOSED");
        send(getRequest(inquiryUrl(inquiryId, "notes")), workspace.adminBearer(), null).andExpect(status().isOk());
        send(getRequest(inquiryUrl(inquiryId, "timeline")), workspace.adminBearer(), null)
                .andExpect(status().isOk());
    }

    // An unknown inquiry answers 404 on every move.
    @Test
    void workflowMoves_onAnUnknownInquiry_answer404() throws Exception {
        Workspace workspace = createSeededWorkspace("Unknown Inquiry Workspace");
        UUID unknownInquiryId = UUID.randomUUID();

        changeStatus(workspace, unknownInquiryId, itemIdOf(workspace.tenantId(), STATUS_LIST, "IN_PROGRESS"), 0, 404);
        closeInquiry(workspace, unknownInquiryId, "No such inquiry", 0, 404);
        send(post(inquiryUrl(unknownInquiryId, "assign")), workspace.adminBearer(),
                json(Map.of("assigneeUserId", newMemberUserId(workspace.tenantId()).toString())))
                .andExpect(status().isNotFound());
    }

    /**
     * Builds the body of a status change.
     */
    private Map<String, Object> statusBody(UUID statusItemId, long version) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("statusItemId", statusItemId.toString());
        fields.put("version", version);
        return fields;
    }

    /**
     * Changes a status as the Admin and expects the given answer.
     */
    private JsonNode changeStatus(Workspace workspace, UUID inquiryId, UUID statusItemId, long version,
            int expectedStatus) throws Exception {
        return readBody(send(post(inquiryUrl(inquiryId, "status")), workspace.adminBearer(),
                json(statusBody(statusItemId, version))).andExpect(status().is(expectedStatus)).andReturn());
    }

    /**
     * Closes an inquiry as the Admin and expects the given answer.
     */
    private JsonNode closeInquiry(Workspace workspace, UUID inquiryId, String reason, long version,
            int expectedStatus) throws Exception {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("reason", reason);
        fields.put("version", version);
        return readBody(send(post(inquiryUrl(inquiryId, "close")), workspace.adminBearer(), json(fields))
                .andExpect(status().is(expectedStatus)).andReturn());
    }
}
