package com.upcraft.crm.master.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.business.support.AbstractCrmIntegrationTest;
import com.upcraft.crm.master.service.MasterSeedService;

/**
 * Helpers for the master list tests: a workspace that already holds the system items (the fixture workspaces of the
 * test base class are created directly in the database, so they never went through provisioning), and short calls to
 * the list endpoints.
 */
public abstract class AbstractMasterIntegrationTest extends AbstractCrmIntegrationTest {

    protected static final String QUERY_TYPE_LIST = "INQUIRY_QUERY_TYPE";
    protected static final String STATUS_LIST = "INQUIRY_STATUS";
    protected static final String FOLLOW_UP_MODE_LIST = "FOLLOW_UP_MODE";
    protected static final String PAGE_QUERY_TYPES = "QUERY_TYPES";
    protected static final String PAGE_FOLLOW_UP_LISTS = "FOLLOW_UP_LISTS";
    /** How many system items the five lists of migration V8 hold in total (5 + 5 + 7 + 5 + 9). */
    protected static final int SYSTEM_ITEM_TOTAL = 31;

    @Autowired
    private MasterSeedService masterSeedService;

    /**
     * Creates a workspace with an Admin and gives it the system items of every list, the way provisioning does.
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
     * Returns the path of the items of one list.
     *
     * @param typeCode the list
     * @return the path
     */
    protected String itemsUrl(String typeCode) {
        return "/api/v1/masters/" + typeCode + "/items";
    }

    /**
     * Builds the body of a new item.
     *
     * @param label the label
     * @return the fields as a map the test may extend
     */
    protected Map<String, Object> itemFields(String label) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("label", label);
        return fields;
    }

    /**
     * Builds the body of a change to an item, carrying over the stored values of the given item.
     *
     * @param storedItem the item as the list endpoint returned it
     * @return the fields (code, label, category, color, sortOrder, version) as a map the test may change
     */
    protected Map<String, Object> updateFieldsOf(JsonNode storedItem) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("code", storedItem.get("code").asString());
        fields.put("label", storedItem.get("label").asString());
        fields.put("category", textOrNull(storedItem, "category"));
        fields.put("color", textOrNull(storedItem, "color"));
        fields.put("sortOrder", storedItem.get("sortOrder").asInt());
        fields.put("version", storedItem.get("version").asLong());
        return fields;
    }

    /**
     * Reads an optional text field; the application leaves empty fields out of its answers.
     */
    private String textOrNull(JsonNode node, String fieldName) {
        JsonNode field = node.path(fieldName);
        return field.isMissingNode() || field.isNull() ? null : field.asString();
    }

    /**
     * Creates a custom item in the INQUIRY_QUERY_TYPE list (a list without categories or colours).
     *
     * @param bearer the Authorization header value of a member who may write the list
     * @param label the label
     * @return the created item
     * @throws Exception when the request fails
     */
    protected JsonNode createQueryType(String bearer, String label) throws Exception {
        return readBody(send(post(itemsUrl(QUERY_TYPE_LIST)), bearer, json(itemFields(label)))
                .andExpect(status().isCreated()).andReturn());
    }

    /**
     * Finds one item of a list by its code, reading the list through the endpoint.
     *
     * @param bearer the Authorization header value of any member
     * @param typeCode the list
     * @param itemCode the item code
     * @return the item
     * @throws Exception when the request fails or the list has no such item
     */
    protected JsonNode findItem(String bearer, String typeCode, String itemCode) throws Exception {
        JsonNode items = readBody(send(getRequest(itemsUrl(typeCode)), bearer, null)
                .andExpect(status().isOk()).andReturn());
        for (JsonNode item : items) {
            if (itemCode.equals(item.get("code").asString())) {
                return item;
            }
        }
        throw new IllegalStateException("No item " + itemCode + " in list " + typeCode);
    }

    /**
     * Counts the stored items of a list of a workspace (read back as superuser, deleted ones included).
     *
     * @param tenantId the workspace
     * @param typeCode the list
     * @return the count
     */
    protected int countStoredItems(UUID tenantId, String typeCode) {
        return Integer.parseInt(readSuperuserString(
                "select count(*)::text from master_item where tenant_id = ? and type_code = ?", tenantId, typeCode));
    }
}
