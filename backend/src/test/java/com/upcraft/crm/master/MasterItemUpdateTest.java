package com.upcraft.crm.master;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.master.support.AbstractMasterIntegrationTest;

/**
 * MD-7: renaming a label leaves the code and category alone; a system item's code and category are locked; an outdated
 * version is a 409; a taken code is a 409; a category or colour the list does not allow is a 400; a code can be made
 * from the label; reordering needs exactly the items of the list.
 */
class MasterItemUpdateTest extends AbstractMasterIntegrationTest {

    // MD-7: a rename of a system status keeps its code and workflow category.
    @Test
    void rename_ofSystemItem_keepsCodeAndCategory() throws Exception {
        Workspace workspace = createSeededWorkspace("Rename Workspace");
        JsonNode inProgress = findItem(workspace.adminBearer(), STATUS_LIST, "IN_PROGRESS");
        Map<String, Object> changes = updateFieldsOf(inProgress);
        changes.put("label", "Working on it");
        changes.put("color", "#ff0000");

        send(patchRequest(itemsUrl(STATUS_LIST) + "/" + inProgress.get("id").asString()), workspace.adminBearer(),
                json(changes)).andExpect(status().isOk()).andExpect(jsonPath("$.label").value("Working on it"))
                .andExpect(jsonPath("$.code").value("IN_PROGRESS")).andExpect(jsonPath("$.category").value("ACTIVE"))
                .andExpect(jsonPath("$.color").value("#FF0000")).andExpect(jsonPath("$.system").value(true))
                .andExpect(jsonPath("$.version").value(1));
    }

    // MD-7: the code and the category of a system item cannot change.
    @Test
    void change_ofSystemItemCodeOrCategory_isLocked() throws Exception {
        Workspace workspace = createSeededWorkspace("System Lock Workspace");
        JsonNode closed = findItem(workspace.adminBearer(), STATUS_LIST, "CLOSED");
        String closedUrl = itemsUrl(STATUS_LIST) + "/" + closed.get("id").asString();
        Map<String, Object> newCode = updateFieldsOf(closed);
        newCode.put("code", "FINISHED");
        Map<String, Object> newCategory = updateFieldsOf(closed);
        newCategory.put("category", "OPEN");

        send(patchRequest(closedUrl), workspace.adminBearer(), json(newCode)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MASTER_ITEM_SYSTEM_LOCKED"));
        send(patchRequest(closedUrl), workspace.adminBearer(), json(newCategory)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MASTER_ITEM_SYSTEM_LOCKED"));
    }

    // MD-7: the editor that loaded an older version is refused.
    @Test
    void update_withAnOutdatedVersion_isRefused() throws Exception {
        Workspace workspace = createSeededWorkspace("Stale Version Workspace");
        JsonNode customItem = createQueryType(workspace.adminBearer(), "Versioned");
        String itemUrl = itemsUrl(QUERY_TYPE_LIST) + "/" + idOf(customItem);
        Map<String, Object> firstChange = updateFieldsOf(customItem);
        firstChange.put("label", "Versioned Two");

        send(patchRequest(itemUrl), workspace.adminBearer(), json(firstChange)).andExpect(status().isOk());
        send(patchRequest(itemUrl), workspace.adminBearer(), json(firstChange)).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MASTER_ITEM_VERSION_CONFLICT"));
    }

    // MD-7: two items of one list cannot share a code, on create or on change; another list may reuse it.
    @Test
    void code_takenInTheSameList_isRefused() throws Exception {
        Workspace workspace = createSeededWorkspace("Code Taken Workspace");
        createQueryType(workspace.adminBearer(), "Dupe");
        JsonNode other = createQueryType(workspace.adminBearer(), "Another One");
        Map<String, Object> takeCode = updateFieldsOf(other);
        takeCode.put("code", "DUPE");

        send(post(itemsUrl(QUERY_TYPE_LIST)), workspace.adminBearer(), json(itemFields("Dupe")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MASTER_ITEM_CODE_TAKEN"));
        send(patchRequest(itemsUrl(QUERY_TYPE_LIST) + "/" + idOf(other)), workspace.adminBearer(), json(takeCode))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MASTER_ITEM_CODE_TAKEN"));
    }

    // MD-7: a code is made from the label when none is given.
    @Test
    void create_withoutACode_makesOneFromTheLabel() throws Exception {
        Workspace workspace = createSeededWorkspace("Derived Code Workspace");

        send(post(itemsUrl(QUERY_TYPE_LIST)), workspace.adminBearer(), json(itemFields("  Needs   review! ")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.code").value("NEEDS_REVIEW"))
                .andExpect(jsonPath("$.label").value("Needs   review!")).andExpect(jsonPath("$.system").value(false))
                .andExpect(jsonPath("$.active").value(true));
    }

    // MD-7: a category outside the list's categories, a category on a list without categories, a missing category and
    // a colour on a list without colours are all 400.
    @Test
    void create_withCategoryOrColourTheListDoesNotAllow_isRefused() throws Exception {
        Workspace workspace = createSeededWorkspace("Category Rules Workspace");
        Map<String, Object> unknownCategory = itemFields("Odd Status");
        unknownCategory.put("category", "NOT_A_CATEGORY");
        Map<String, Object> missingCategory = itemFields("Plain Status");
        Map<String, Object> categoryOnPlainList = itemFields("Categorised Type");
        categoryOnPlainList.put("category", "OPEN");
        Map<String, Object> colourOnPlainList = itemFields("Coloured Type");
        colourOnPlainList.put("color", "#112233");

        send(post(itemsUrl(STATUS_LIST)), workspace.adminBearer(), json(unknownCategory))
                .andExpect(status().isBadRequest());
        send(post(itemsUrl(STATUS_LIST)), workspace.adminBearer(), json(missingCategory))
                .andExpect(status().isBadRequest());
        send(post(itemsUrl(QUERY_TYPE_LIST)), workspace.adminBearer(), json(categoryOnPlainList))
                .andExpect(status().isBadRequest());
        send(post(itemsUrl(QUERY_TYPE_LIST)), workspace.adminBearer(), json(colourOnPlainList))
                .andExpect(status().isBadRequest());
    }

    // MD-7: reordering needs exactly the items of the list; the right body changes the order of the list.
    @Test
    void reorder_needsEveryItemExactlyOnce() throws Exception {
        Workspace workspace = createSeededWorkspace("Reorder Workspace");
        String reorderUrl = "/api/v1/masters/" + QUERY_TYPE_LIST + "/reorder";
        JsonNode currentItems = readBody(send(getRequest(itemsUrl(QUERY_TYPE_LIST)), workspace.adminBearer(), null)
                .andExpect(status().isOk()).andReturn());
        List<String> reversedIds = new ArrayList<>();
        currentItems.forEach(item -> reversedIds.add(0, item.get("id").asString()));
        List<String> missingOne = new ArrayList<>(reversedIds);
        missingOne.remove(0);

        send(post(reorderUrl), workspace.adminBearer(), json(Map.of("orderedItemIds", missingOne)))
                .andExpect(status().isBadRequest());
        send(post(reorderUrl), workspace.adminBearer(), json(Map.of("orderedItemIds", reversedIds)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(reversedIds.get(0)));
        send(getRequest(itemsUrl(QUERY_TYPE_LIST)), workspace.adminBearer(), null)
                .andExpect(jsonPath("$[0].id").value(reversedIds.get(0)))
                .andExpect(jsonPath("$[4].id").value(reversedIds.get(4)));
    }
}
