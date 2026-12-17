package com.upcraft.crm.engagement.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.business.support.AbstractCrmIntegrationTest;
import com.upcraft.crm.master.service.MasterSeedService;

/**
 * Helpers for the engagement tests: a parent registered through the test lookup, short calls to the test-only endpoints
 * that stand in for a parent module's controller, and read-back of what was stored.
 */
public abstract class AbstractEngagementIntegrationTest extends AbstractCrmIntegrationTest {

    /** The page that guards the test parent (see {@link TestParentLookup}). */
    protected static final String GUARDING_PAGE = "CONTACTS";

    @Autowired
    protected TestParentLookup testParentLookup;

    @Autowired
    private MasterSeedService masterSeedService;

    /**
     * Registers a parent in a workspace.
     *
     * @param workspace the workspace
     * @return the parent id
     */
    protected UUID newParent(Workspace workspace) {
        return testParentLookup.registerParent(workspace.tenantId());
    }

    /**
     * Returns the path of one of the test endpoints of a parent.
     *
     * @param parentId the parent
     * @param endpointName notes, assignments or timeline
     * @return the path
     */
    protected String engagementUrl(UUID parentId, String endpointName) {
        return "/api/v1/test-probe/engagement/" + parentId + "/" + endpointName;
    }

    /**
     * Adds a note through the endpoint and expects it to be created.
     *
     * @param bearer the Authorization header value of a member who may write
     * @param parentId the parent
     * @param noteText the text
     * @return the created note
     * @throws Exception when the request fails
     */
    protected JsonNode addNote(String bearer, UUID parentId, String noteText) throws Exception {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("body", noteText);
        return readBody(send(post(engagementUrl(parentId, "notes")), bearer, json(fields))
                .andExpect(status().isCreated()).andReturn());
    }

    /**
     * Counts the stored rows of one table for a parent (read back as superuser, deleted rows included).
     *
     * @param tableName history_event, note or assignment
     * @param parentId the parent
     * @return the count
     */
    protected int countStoredRows(String tableName, UUID parentId) {
        return Integer.parseInt(readSuperuserString(
                "select count(*)::text from " + tableName + " where parent_id = ?", parentId));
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
     * Creates a workspace and gives it the system items of every list (fixture workspaces never went through
     * provisioning, which is what seeds them).
     *
     * @param workspaceName the workspace name
     * @return the workspace
     * @throws Exception when the sign-in fails
     */
    protected Workspace createSeededWorkspace(String workspaceName) throws Exception {
        Workspace workspace = createWorkspace(workspaceName);
        callAsTenant(workspace.tenantId(), () -> masterSeedService.seedMissingItems(workspace.tenantId()));
        return workspace;
    }

    /**
     * Reads the id of a system list item (read back as superuser).
     *
     * @param tenantId the workspace
     * @param typeCode the list, for example FOLLOW_UP_MODE
     * @param itemCode the item, for example CALL
     * @return the item id
     */
    protected UUID itemIdOf(UUID tenantId, String typeCode, String itemCode) {
        return UUID.fromString(readSuperuserString(
                "select id::text from master_item where tenant_id = ? and type_code = ? and code = ?", tenantId,
                typeCode, itemCode));
    }

    /**
     * Creates a business with one contact through the API.
     *
     * @param workspace the workspace
     * @return the contact id
     * @throws Exception when a request fails
     */
    protected UUID newContactId(Workspace workspace) throws Exception {
        UUID businessId = idOf(createBusiness(workspace.adminBearer(), "Business " + UUID.randomUUID()));
        return idOf(createContact(workspace.adminBearer(), businessId, "Contact " + UUID.randomUUID()));
    }

    /**
     * Builds the body of a new follow-up: a call due at the given time.
     *
     * @param tenantId the workspace
     * @param dueAt when the follow-up is due
     * @return the fields as a map the test may extend
     */
    protected Map<String, Object> followUpFields(UUID tenantId, Instant dueAt) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("subject", "Call about the offer");
        fields.put("modeItemId", itemIdOf(tenantId, "FOLLOW_UP_MODE", "CALL").toString());
        fields.put("scheduledAt", dueAt.toString());
        return fields;
    }

    /**
     * Schedules a follow-up through the endpoint and expects it to be created.
     *
     * @param bearer the Authorization header value of a member who may write
     * @param parentId the parent
     * @param fields the body
     * @return the created follow-up
     * @throws Exception when the request fails
     */
    protected JsonNode createFollowUp(String bearer, UUID parentId, Map<String, Object> fields) throws Exception {
        return readBody(send(post(engagementUrl(parentId, "follow-ups")), bearer, json(fields))
                .andExpect(status().isCreated()).andReturn());
    }

    /**
     * Returns the path of one action on a follow-up (complete, reschedule or cancel).
     *
     * @param parentId the parent
     * @param followUpId the follow-up
     * @param action the action word
     * @return the path
     */
    protected String followUpActionUrl(UUID parentId, String followUpId, String action) {
        return engagementUrl(parentId, "follow-ups") + "/" + followUpId + "/" + action;
    }

    /**
     * Reads the stored event codes of a parent, oldest first, as one comma-separated text.
     *
     * @param parentId the parent
     * @return the codes
     */
    protected String storedEventTypes(UUID parentId) {
        return readSuperuserString("select coalesce(string_agg(event_type, ',' order by occurred_at, id), '') "
                + "from history_event where parent_id = ?", parentId);
    }
}
