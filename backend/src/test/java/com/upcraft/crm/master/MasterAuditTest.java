package com.upcraft.crm.master;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.master.support.AbstractMasterIntegrationTest;

/**
 * MD-6, the audit half: every create, change, deactivation, reactivation, reorder and delete of a list item writes one
 * audit entry in the same transaction, with the list, the code and the changed field names but never the label.
 */
class MasterAuditTest extends AbstractMasterIntegrationTest {

    private static final String SECRET_LABEL = "Confidential Wording";

    // MD-6: one entry per action, on the item, in the business, without the label text.
    @Test
    void everyChange_isAuditedWithoutLabels() throws Exception {
        Workspace workspace = createSeededWorkspace("Master Audit Workspace");
        String adminBearer = workspace.adminBearer();
        JsonNode createdItem = createQueryType(adminBearer, SECRET_LABEL);
        UUID itemId = idOf(createdItem);
        String itemUrl = itemsUrl(QUERY_TYPE_LIST) + "/" + itemId;

        Map<String, Object> changes = updateFieldsOf(createdItem);
        changes.put("label", "Confidential Wording Two");
        send(patchRequest(itemUrl), adminBearer, json(changes)).andExpect(status().isOk());
        send(post(itemUrl + "/deactivate"), adminBearer, null).andExpect(status().isOk());
        send(post(itemUrl + "/reactivate"), adminBearer, null).andExpect(status().isOk());
        send(post(itemsUrl(QUERY_TYPE_LIST).replace("/items", "/reorder")), adminBearer, json(reversedOrder(adminBearer)))
                .andExpect(status().isOk());
        send(deleteRequest(itemUrl), adminBearer, null).andExpect(status().isNoContent());

        for (String action : List.of("MASTER_ITEM_CREATED", "MASTER_ITEM_UPDATED", "MASTER_ITEM_DEACTIVATED",
                "MASTER_ITEM_ACTIVATED", "MASTER_ITEM_DELETED")) {
            assertThat(readSuperuserString("select count(*)::text from audit_log where tenant_id = ? "
                    + "and action = ? and entity_type = 'MASTER_ITEM' and entity_id = ?", workspace.tenantId(),
                    action, itemId)).as(action).isEqualTo("1");
        }
        assertThat(readSuperuserString("select count(*)::text from audit_log where tenant_id = ? "
                + "and action = 'MASTER_ITEMS_REORDERED'", workspace.tenantId())).isEqualTo("1");
        assertThat(readSuperuserString("select changes::text from audit_log where tenant_id = ? and entity_id = ? "
                + "and action = 'MASTER_ITEM_UPDATED'", workspace.tenantId(), itemId))
                .contains("label").doesNotContain("Confidential");
        assertThat(readSuperuserString("select string_agg(changes::text, ' ') from audit_log "
                + "where tenant_id = ? and action like 'MASTER_ITEM%'", workspace.tenantId()))
                .doesNotContain("Confidential");
    }

    // MD-6: a refused change (wrong version) writes no audit entry.
    @Test
    void refusedChange_writesNoAuditEntry() throws Exception {
        Workspace workspace = createSeededWorkspace("Master Audit Refused Workspace");
        JsonNode createdItem = createQueryType(workspace.adminBearer(), "Audit Refusal");
        Map<String, Object> staleChange = updateFieldsOf(createdItem);
        staleChange.put("label", "Audit Refusal Two");
        staleChange.put("version", 99);

        send(patchRequest(itemsUrl(QUERY_TYPE_LIST) + "/" + idOf(createdItem)), workspace.adminBearer(),
                json(staleChange)).andExpect(status().isConflict());

        assertThat(readSuperuserString("select count(*)::text from audit_log where tenant_id = ? "
                + "and action = 'MASTER_ITEM_UPDATED'", workspace.tenantId())).isEqualTo("0");
    }

    /**
     * Builds the reorder body that lists every item of the list in the reverse of its current order.
     */
    private Map<String, Object> reversedOrder(String bearer) throws Exception {
        JsonNode currentItems = readBody(send(getRequest(itemsUrl(QUERY_TYPE_LIST)), bearer, null)
                .andExpect(status().isOk()).andReturn());
        List<String> reversedIds = new ArrayList<>();
        currentItems.forEach(item -> reversedIds.add(0, item.get("id").asString()));
        return Map.of("orderedItemIds", reversedIds);
    }
}
