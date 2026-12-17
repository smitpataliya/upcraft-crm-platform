package com.upcraft.crm.master;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.master.service.MasterUsageCounter;
import com.upcraft.crm.master.support.AbstractMasterIntegrationTest;

/**
 * MD-5: an item that records still refer to cannot be deleted (409 MASTER_ITEM_IN_USE); deactivating it hides it from
 * the active list while it stays in the full list; a system item cannot be deleted; the last active item of a category
 * cannot be taken out. A test counter stands in for the module that will later use the INQUIRY_QUERY_TYPE list.
 */
class MasterDeactivateDeleteTest extends AbstractMasterIntegrationTest {

    private static final Set<UUID> ITEM_IDS_REPORTED_AS_IN_USE = ConcurrentHashMap.newKeySet();

    /**
     * Registers a usage counter for the INQUIRY_QUERY_TYPE list that reports the ids a test put into the set.
     */
    @TestConfiguration
    static class UsageCounterConfiguration {

        /**
         * The test counter.
         *
         * @return a counter that answers 1 for the ids in the set and 0 for every other id
         */
        @Bean
        MasterUsageCounter queryTypeUsageCounter() {
            return new MasterUsageCounter() {
                @Override
                public String typeCode() {
                    return QUERY_TYPE_LIST;
                }

                @Override
                public long countUsage(UUID masterItemId) {
                    return ITEM_IDS_REPORTED_AS_IN_USE.contains(masterItemId) ? 1 : 0;
                }
            };
        }
    }

    // MD-5: an item in use is refused with 409 MASTER_ITEM_IN_USE and stays; once nothing uses it, it can go.
    @Test
    void delete_whenItemIsInUse_isRefusedUntilItIsFree() throws Exception {
        Workspace workspace = createSeededWorkspace("In Use Workspace");
        JsonNode customItem = createQueryType(workspace.adminBearer(), "Used Type");
        UUID itemId = idOf(customItem);
        ITEM_IDS_REPORTED_AS_IN_USE.add(itemId);

        send(deleteRequest(itemsUrl(QUERY_TYPE_LIST) + "/" + itemId), workspace.adminBearer(), null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MASTER_ITEM_IN_USE"));
        assertThat(findItem(workspace.adminBearer(), QUERY_TYPE_LIST, "USED_TYPE")).isNotNull();

        ITEM_IDS_REPORTED_AS_IN_USE.remove(itemId);
        send(deleteRequest(itemsUrl(QUERY_TYPE_LIST) + "/" + itemId), workspace.adminBearer(), null)
                .andExpect(status().isNoContent());
    }

    // MD-5: a system item cannot be deleted.
    @Test
    void delete_whenSystemItem_isRefused() throws Exception {
        Workspace workspace = createSeededWorkspace("System Delete Workspace");
        JsonNode systemItem = findItem(workspace.adminBearer(), QUERY_TYPE_LIST, "GENERAL");

        send(deleteRequest(itemsUrl(QUERY_TYPE_LIST) + "/" + systemItem.get("id").asString()),
                workspace.adminBearer(), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MASTER_ITEM_SYSTEM_LOCKED"));
    }

    // MD-5: a deleted item is only marked (status 9, deleted_at), disappears from the lists and frees its code.
    @Test
    void delete_whenFreeCustomItem_marksItDeletedAndFreesTheCode() throws Exception {
        Workspace workspace = createSeededWorkspace("Free Delete Workspace");
        JsonNode customItem = createQueryType(workspace.adminBearer(), "Short Lived");

        send(deleteRequest(itemsUrl(QUERY_TYPE_LIST) + "/" + idOf(customItem)), workspace.adminBearer(), null)
                .andExpect(status().isNoContent());

        assertThat(readSuperuserString("select status || '|' || (deleted_at is not null) || '|' || is_active "
                + "from master_item where id = ?", idOf(customItem))).isEqualTo("9|true|true");
        send(getRequest(itemsUrl(QUERY_TYPE_LIST)), workspace.adminBearer(), null)
                .andExpect(jsonPath("$[?(@.code == 'SHORT_LIVED')]").isEmpty());
        createQueryType(workspace.adminBearer(), "Short Lived");
    }

    // MD-5: deactivated items leave the active list, stay in the full list, and can come back.
    @Test
    void deactivate_hidesFromTheActiveListAndKeepsInTheFullList() throws Exception {
        Workspace workspace = createSeededWorkspace("Deactivate Workspace");
        JsonNode customItem = createQueryType(workspace.adminBearer(), "Sleeping Type");
        String itemUrl = itemsUrl(QUERY_TYPE_LIST) + "/" + idOf(customItem);

        send(post(itemUrl + "/deactivate"), workspace.adminBearer(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        send(getRequest(itemsUrl(QUERY_TYPE_LIST) + "?active=true"), workspace.adminBearer(), null)
                .andExpect(jsonPath("$[?(@.code == 'SLEEPING_TYPE')]").isEmpty());
        send(getRequest(itemsUrl(QUERY_TYPE_LIST)), workspace.adminBearer(), null)
                .andExpect(jsonPath("$[?(@.code == 'SLEEPING_TYPE')]").isNotEmpty());
        send(post(itemUrl + "/reactivate"), workspace.adminBearer(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
    }

    // MD-5: the only active item of a workflow category cannot be deactivated or deleted.
    @Test
    void deactivate_whenLastActiveItemOfItsCategory_isRefused() throws Exception {
        Workspace workspace = createSeededWorkspace("Last In Category Workspace");
        JsonNode newStatus = findItem(workspace.adminBearer(), STATUS_LIST, "NEW");

        send(post(itemsUrl(STATUS_LIST) + "/" + newStatus.get("id").asString() + "/deactivate"),
                workspace.adminBearer(), null).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MASTER_ITEM_LAST_IN_CATEGORY"));
    }
}
