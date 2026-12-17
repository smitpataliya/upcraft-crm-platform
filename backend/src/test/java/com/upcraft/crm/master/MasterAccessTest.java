package com.upcraft.crm.master;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.master.support.AbstractMasterIntegrationTest;

/**
 * MD-6, the access half: every signed-in member may read a list (so dropdowns work everywhere); changing a list needs
 * Write on the page that guards it (QUERY_TYPES for the inquiry lists, FOLLOW_UP_LISTS for the follow-up and
 * communication lists); an unknown list is not found; a request without a token is refused.
 */
class MasterAccessTest extends AbstractMasterIntegrationTest {

    // MD-6: a member whose role has no page right at all can still read a list.
    @Test
    void read_isOpenToEverySignedInMember() throws Exception {
        Workspace workspace = createSeededWorkspace("Read Open Workspace");
        String memberWithNoRights = memberBearer(workspace.tenantId());

        send(getRequest(itemsUrl(STATUS_LIST)), memberWithNoRights, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));
        send(getRequest("/api/v1/master-types"), memberWithNoRights, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));
    }

    // MD-6: Read on the page is not enough to add an item; Write is.
    @Test
    void create_needsWriteOnTheListsPage() throws Exception {
        Workspace workspace = createSeededWorkspace("Write Needed Workspace");
        String readOnlyMember = memberBearer(workspace.tenantId(), grant(PAGE_QUERY_TYPES, true, false));
        String writerMember = memberBearer(workspace.tenantId(), grant(PAGE_QUERY_TYPES, true, true));

        send(post(itemsUrl(QUERY_TYPE_LIST)), readOnlyMember, json(itemFields("Read Only Try")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        send(post(itemsUrl(QUERY_TYPE_LIST)), writerMember, json(itemFields("Writer Item")))
                .andExpect(status().isCreated());
    }

    // MD-6: Write on one list's page gives nothing on a list that another page guards.
    @Test
    void create_onAListOfAnotherPage_isRefused() throws Exception {
        Workspace workspace = createSeededWorkspace("Other Page Workspace");
        String followUpWriter = memberBearer(workspace.tenantId(), grant(PAGE_FOLLOW_UP_LISTS, true, true));
        Map<String, Object> modeFields = itemFields("Carrier Pigeon");
        modeFields.put("category", "VISIT");

        send(post(itemsUrl(QUERY_TYPE_LIST)), followUpWriter, json(itemFields("Wrong Page Item")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        send(post(itemsUrl(FOLLOW_UP_MODE_LIST)), followUpWriter, json(modeFields)).andExpect(status().isCreated());
    }

    // MD-6: a member cannot change an item through a list they may not write, even when they know the item id.
    @Test
    void change_throughAListOfAnotherPage_isRefused() throws Exception {
        Workspace workspace = createSeededWorkspace("Other Page Change Workspace");
        String followUpWriter = memberBearer(workspace.tenantId(), grant(PAGE_FOLLOW_UP_LISTS, true, true));
        JsonNode queryType = findItem(workspace.adminBearer(), QUERY_TYPE_LIST, "OTHER");
        String itemUrl = itemsUrl(QUERY_TYPE_LIST) + "/" + queryType.get("id").asString();

        send(patchRequest(itemUrl), followUpWriter, json(updateFieldsOf(queryType)))
                .andExpect(status().isForbidden());
        send(post(itemUrl + "/deactivate"), followUpWriter, null).andExpect(status().isForbidden());
        send(post(itemUrl + "/reactivate"), followUpWriter, null).andExpect(status().isForbidden());
        send(post("/api/v1/masters/" + QUERY_TYPE_LIST + "/reorder"), followUpWriter,
                json(Map.of("orderedItemIds", List.of(queryType.get("id").asString()))))
                .andExpect(status().isForbidden());
        send(deleteRequest(itemUrl), followUpWriter, null).andExpect(status().isForbidden());
    }

    // MD-6: an unknown list is 404 MASTER_TYPE_NOT_FOUND for reads and writes; no token is 401.
    @Test
    void unknownListAndMissingToken_areRefused() throws Exception {
        Workspace workspace = createSeededWorkspace("Unknown List Workspace");

        send(getRequest(itemsUrl("NO_SUCH_LIST")), workspace.adminBearer(), null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MASTER_TYPE_NOT_FOUND"));
        send(post(itemsUrl("NO_SUCH_LIST")), workspace.adminBearer(), json(itemFields("Ghost")))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("MASTER_TYPE_NOT_FOUND"));
        mockMvc.perform(getRequest(itemsUrl(STATUS_LIST))).andExpect(status().isUnauthorized());
    }
}
