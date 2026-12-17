package com.upcraft.crm.inquiry.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import tools.jackson.databind.JsonNode;

import com.upcraft.crm.master.support.AbstractMasterIntegrationTest;

/**
 * Helpers for the inquiry tests: seeded workspaces (the fixture workspaces never went through provisioning, which seeds
 * the system lists), short calls to the inquiry endpoints with a real sign-in, and read-back of what was stored.
 */
public abstract class AbstractInquiryIntegrationTest extends AbstractMasterIntegrationTest {

    /** The inquiries endpoint. */
    protected static final String INQUIRIES_URL = "/api/v1/inquiries";

    /** The page that guards every inquiry endpoint. */
    protected static final String INQUIRIES_PAGE = "INQUIRIES";

    /**
     * Returns the path of one inquiry, or of an endpoint below it.
     *
     * @param inquiryId the inquiry
     * @param endpointName for example notes, assign or close; empty for the inquiry itself
     * @return the path
     */
    protected String inquiryUrl(UUID inquiryId, String endpointName) {
        String inquiryPath = INQUIRIES_URL + "/" + inquiryId;
        return endpointName.isEmpty() ? inquiryPath : inquiryPath + "/" + endpointName;
    }

    /**
     * Reads the id of a system list item (read back as superuser).
     *
     * @param tenantId the workspace
     * @param typeCode the list, for example INQUIRY_STATUS
     * @param itemCode the item, for example NEW
     * @return the item id
     */
    protected UUID itemIdOf(UUID tenantId, String typeCode, String itemCode) {
        return UUID.fromString(readSuperuserString(
                "select id::text from master_item where tenant_id = ? and type_code = ? and code = ?", tenantId,
                typeCode, itemCode));
    }

    /**
     * Builds the body of a valid manual inquiry (query type GENERAL, no business).
     *
     * @param tenantId the workspace
     * @return the fields as a map the test may change
     */
    protected Map<String, Object> inquiryFields(UUID tenantId) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("requesterName", "Priya Sharma");
        fields.put("requesterEmail", "priya.sharma@example.test");
        fields.put("queryTypeItemId", itemIdOf(tenantId, QUERY_TYPE_LIST, "GENERAL").toString());
        fields.put("subject", "Pricing for the team plan");
        fields.put("message", "We are 25 people and want a quote.\nPlease call after 3 pm.");
        return fields;
    }

    /**
     * Creates an inquiry through the endpoint and expects it to be created.
     *
     * @param bearer the Authorization header value of a member who may write inquiries
     * @param fields the body
     * @return the created inquiry
     * @throws Exception when the request fails
     */
    protected JsonNode createInquiry(String bearer, Map<String, Object> fields) throws Exception {
        return readBody(send(post(INQUIRIES_URL), bearer, json(fields)).andExpect(status().isCreated()).andReturn());
    }

    /**
     * Creates a valid inquiry as the workspace Admin.
     *
     * @param workspace the workspace
     * @return the created inquiry
     * @throws Exception when the request fails
     */
    protected JsonNode newInquiry(Workspace workspace) throws Exception {
        return createInquiry(workspace.adminBearer(), inquiryFields(workspace.tenantId()));
    }

    /**
     * Builds the body of an edit that keeps the stored query type and states the business and company name.
     *
     * @param storedInquiry the inquiry as last read (its query type and version are reused)
     * @param businessId the business to link, or null to leave the inquiry unlinked
     * @param companyName the company name, or null to clear it
     * @return the fields as a map the test may change
     */
    protected Map<String, Object> updateInquiryFields(JsonNode storedInquiry, UUID businessId, String companyName) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("businessId", businessId == null ? null : businessId.toString());
        fields.put("queryTypeItemId", storedInquiry.get("queryType").get("id").asString());
        fields.put("companyName", companyName);
        fields.put("version", storedInquiry.get("version").asLong());
        return fields;
    }

    /**
     * Creates a custom status in the INQUIRY_STATUS list.
     *
     * @param workspace the workspace
     * @param label the label
     * @param category the group: OPEN, ACTIVE, CONVERTED or CLOSED
     * @return the new item id
     * @throws Exception when the request fails
     */
    protected UUID createStatus(Workspace workspace, String label, String category) throws Exception {
        Map<String, Object> fields = itemFields(label);
        fields.put("category", category);
        JsonNode createdStatus = readBody(send(post(itemsUrl(STATUS_LIST)), workspace.adminBearer(), json(fields))
                .andExpect(status().isCreated()).andReturn());
        return idOf(createdStatus);
    }

    /**
     * Creates an active member of a workspace through fixtures.
     *
     * @param tenantId the workspace
     * @return the member's account id
     */
    protected UUID newMemberUserId(UUID tenantId) {
        UUID roleId = createRoleFixture(tenantId, "Role " + UUID.randomUUID());
        return createMemberFixture(tenantId, roleId, uniqueEmail());
    }

    /**
     * Assigns a person through the assign endpoint and expects it to work.
     *
     * @param bearer the Authorization header value of a member who may write inquiries
     * @param inquiryId the inquiry
     * @param assigneeUserId the person
     * @return the inquiry after the assignment
     * @throws Exception when the request fails
     */
    protected JsonNode assignInquiry(String bearer, UUID inquiryId, UUID assigneeUserId) throws Exception {
        return readBody(send(post(inquiryUrl(inquiryId, "assign")), bearer,
                json(Map.of("assigneeUserId", assigneeUserId.toString()))).andExpect(status().isOk()).andReturn());
    }

    /**
     * Builds the body of a follow-up due tomorrow.
     *
     * @param tenantId the workspace
     * @return the fields
     */
    protected Map<String, Object> followUpFields(UUID tenantId) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("subject", "Call about the offer");
        fields.put("modeItemId", itemIdOf(tenantId, FOLLOW_UP_MODE_LIST, "CALL").toString());
        fields.put("scheduledAt", Instant.now().plus(Duration.ofDays(1)).toString());
        return fields;
    }

    /**
     * Builds the body of a conversation that started a minute ago.
     *
     * @param tenantId the workspace
     * @return the fields
     */
    protected Map<String, Object> communicationFields(UUID tenantId) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("typeItemId", itemIdOf(tenantId, "COMMUNICATION_TYPE", "CALL").toString());
        fields.put("direction", "OUTBOUND");
        fields.put("subject", "Call");
        fields.put("startedAt", Instant.now().minus(Duration.ofMinutes(1)).toString());
        return fields;
    }

    /**
     * Counts the stored inquiries of a workspace (read back as superuser, deleted ones included).
     *
     * @param tenantId the workspace
     * @return the count
     */
    protected int countStoredInquiries(UUID tenantId) {
        return Integer.parseInt(readSuperuserString("select count(*)::text from inquiry where tenant_id = ?",
                tenantId));
    }

    /**
     * Reads the stored history codes of an inquiry, oldest first, as one comma-separated text.
     *
     * @param inquiryId the inquiry
     * @return the codes
     */
    protected String storedEventTypes(UUID inquiryId) {
        return readSuperuserString("select coalesce(string_agg(event_type, ',' order by occurred_at, id), '') "
                + "from history_event where parent_id = ?", inquiryId);
    }

    /**
     * Counts the audit entries of an inquiry.
     *
     * @param inquiryId the inquiry
     * @return the count
     */
    protected int countAuditEntries(UUID inquiryId) {
        return Integer.parseInt(readSuperuserString(
                "select count(*)::text from audit_log where entity_type = 'INQUIRY' and entity_id = ?", inquiryId));
    }

    /**
     * Counts the stored rows of an engagement table for an inquiry.
     *
     * @param tableName history_event, note, assignment, follow_up or communication_log
     * @param inquiryId the inquiry
     * @return the count
     */
    protected int countStoredRows(String tableName, UUID inquiryId) {
        return Integer.parseInt(readSuperuserString(
                "select count(*)::text from " + tableName + " where parent_id = ?", inquiryId));
    }
}
