package com.upcraft.crm.business;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.upcraft.crm.business.support.AbstractCrmIntegrationTest;

/**
 * BC-2 and BC-3: one workspace never sees, changes or attaches to another workspace's businesses and contacts. Every
 * endpoint is called by the Admin of workspace B with the ids of workspace A, and each answer must be the same 404 as
 * for an id that does not exist.
 */
class BusinessContactIsolationTest extends AbstractCrmIntegrationTest {

    // BC-2: every business endpoint treats another workspace's business as not found, and lists never include it.
    @Test
    void businessEndpoints_whenCalledWithAnotherWorkspacesId_answerNotFound() throws Exception {
        Workspace workspaceA = createWorkspace("Isolation A");
        Workspace workspaceB = createWorkspace("Isolation B");
        UUID businessOfA = idOf(createBusiness(workspaceA.adminBearer(), "Secret Co of A"));
        String url = BUSINESSES_URL + "/" + businessOfA;
        String bearerB = workspaceB.adminBearer();
        Map<String, Object> edit = businessFields("Hijacked");
        edit.put("version", 0);

        send(getRequest(url), bearerB, null).andExpect(status().isNotFound());
        send(getRequest(url + "/summary"), bearerB, null).andExpect(status().isNotFound());
        send(patchRequest(url), bearerB, json(edit)).andExpect(status().isNotFound());
        send(post(url + "/deactivate"), bearerB, null).andExpect(status().isNotFound());
        send(post(url + "/activate"), bearerB, null).andExpect(status().isNotFound());
        send(deleteRequest(url), bearerB, null).andExpect(status().isNotFound());
        send(getRequest(url + "/contacts"), bearerB, null).andExpect(status().isNotFound());
        send(getRequest(BUSINESSES_URL), bearerB, null).andExpect(jsonPath("$.totalElements").value(0));
        send(getRequest(BUSINESSES_URL + "?q=Secret"), bearerB, null).andExpect(jsonPath("$.totalElements").value(0));
        send(getRequest(url), workspaceA.adminBearer(), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Secret Co of A"));
    }

    // BC-3: every contact endpoint treats another workspace's contact as not found, including creating under a
    // business of another workspace.
    @Test
    void contactEndpoints_whenCalledWithAnotherWorkspacesIds_answerNotFound() throws Exception {
        Workspace workspaceA = createWorkspace("Contact Isolation A");
        Workspace workspaceB = createWorkspace("Contact Isolation B");
        UUID businessOfA = idOf(createBusiness(workspaceA.adminBearer(), "Home of A"));
        UUID contactOfA = idOf(createContact(workspaceA.adminBearer(), businessOfA, "Private Person"));
        UUID businessOfB = idOf(createBusiness(workspaceB.adminBearer(), "Home of B"));
        String bearerB = workspaceB.adminBearer();
        String url = CONTACTS_URL + "/" + contactOfA;
        Map<String, Object> edit = contactFields(null, "Hijacked");
        edit.put("active", true);
        edit.put("emailUnsubscribed", false);
        edit.put("version", 0);

        send(getRequest(url), bearerB, null).andExpect(status().isNotFound());
        send(patchRequest(url), bearerB, json(edit)).andExpect(status().isNotFound());
        send(deleteRequest(url), bearerB, null).andExpect(status().isNotFound());
        send(post(CONTACTS_URL), bearerB, json(contactFields(businessOfA, "Intruder")))
                .andExpect(status().isNotFound());
        send(getRequest(CONTACTS_URL), bearerB, null).andExpect(jsonPath("$.totalElements").value(0));
        send(getRequest(CONTACTS_URL + "?businessId=" + businessOfA), bearerB, null)
                .andExpect(jsonPath("$.totalElements").value(0));
        send(getRequest(CONTACTS_URL + "?q=Private"), bearerB, null).andExpect(jsonPath("$.totalElements").value(0));
        send(getRequest(BUSINESSES_URL + "/" + businessOfB + "/contacts"), bearerB, null)
                .andExpect(jsonPath("$.length()").value(0));
        send(getRequest(url), workspaceA.adminBearer(), null).andExpect(status().isOk());
    }

    // Business and contact names of one workspace never appear in another's contact list through the business name.
    @Test
    void contactList_whenWorkspacesShareNames_showsOnlyOwnRows() throws Exception {
        Workspace workspaceA = createWorkspace("Same Names A");
        Workspace workspaceB = createWorkspace("Same Names B");
        UUID businessOfA = idOf(createBusiness(workspaceA.adminBearer(), "Twin Co"));
        UUID businessOfB = idOf(createBusiness(workspaceB.adminBearer(), "Twin Co"));
        createContact(workspaceA.adminBearer(), businessOfA, "Twin Person");
        createContact(workspaceB.adminBearer(), businessOfB, "Twin Person");

        send(getRequest(CONTACTS_URL), workspaceA.adminBearer(), null)
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].businessId").value(businessOfA.toString()));
        send(getRequest(CONTACTS_URL), workspaceB.adminBearer(), null)
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].businessId").value(businessOfB.toString()));
    }
}
