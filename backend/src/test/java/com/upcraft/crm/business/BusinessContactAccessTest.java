package com.upcraft.crm.business;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.upcraft.crm.business.support.AbstractCrmIntegrationTest;

/**
 * BC-5: the page-access matrix decides. A member with no right gets 403, with read only can look but not change, and
 * with write can change; the Businesses and Contacts pages are separate, so reading one never opens the other.
 */
class BusinessContactAccessTest extends AbstractCrmIntegrationTest {

    // No right on Businesses: every business endpoint is 403.
    @Test
    void businessEndpoints_whenMemberHasNoBusinessesRight_areForbidden() throws Exception {
        Workspace workspace = createWorkspace("No Right Workspace");
        UUID businessId = idOf(createBusiness(workspace.adminBearer(), "Guarded Co"));
        String bearer = memberBearer(workspace.tenantId(), grant("CONTACTS", true, true));
        String url = BUSINESSES_URL + "/" + businessId;
        Map<String, Object> edit = businessFields("X");
        edit.put("version", 0);

        send(getRequest(BUSINESSES_URL), bearer, null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        send(getRequest(url), bearer, null).andExpect(status().isForbidden());
        send(getRequest(url + "/summary"), bearer, null).andExpect(status().isForbidden());
        send(post(BUSINESSES_URL), bearer, json(businessFields("New"))).andExpect(status().isForbidden());
        send(patchRequest(url), bearer, json(edit)).andExpect(status().isForbidden());
        send(post(url + "/deactivate"), bearer, null).andExpect(status().isForbidden());
        send(post(url + "/activate"), bearer, null).andExpect(status().isForbidden());
        send(deleteRequest(url), bearer, null).andExpect(status().isForbidden());
    }

    // Read only on Businesses: reads work, every change is 403 and nothing changes.
    @Test
    void businessEndpoints_whenMemberCanOnlyRead_allowReadsAndRefuseChanges() throws Exception {
        Workspace workspace = createWorkspace("Read Only Workspace");
        UUID businessId = idOf(createBusiness(workspace.adminBearer(), "Read Only Co"));
        String bearer = memberBearer(workspace.tenantId(), grant("BUSINESSES", true, false));
        String url = BUSINESSES_URL + "/" + businessId;
        Map<String, Object> edit = businessFields("Changed");
        edit.put("version", 0);

        send(getRequest(BUSINESSES_URL), bearer, null).andExpect(status().isOk());
        send(getRequest(url), bearer, null).andExpect(status().isOk());
        send(getRequest(url + "/summary"), bearer, null).andExpect(status().isOk());
        send(post(BUSINESSES_URL), bearer, json(businessFields("New"))).andExpect(status().isForbidden());
        send(patchRequest(url), bearer, json(edit)).andExpect(status().isForbidden());
        send(post(url + "/deactivate"), bearer, null).andExpect(status().isForbidden());
        send(deleteRequest(url), bearer, null).andExpect(status().isForbidden());

        send(getRequest(url), workspace.adminBearer(), null)
                .andExpect(jsonPath("$.name").value("Read Only Co")).andExpect(jsonPath("$.active").value(true));
    }

    // Write on Businesses (which includes read) may change businesses.
    @Test
    void businessEndpoints_whenMemberCanWrite_mayChange() throws Exception {
        Workspace workspace = createWorkspace("Write Workspace");
        String bearer = memberBearer(workspace.tenantId(), grant("BUSINESSES", true, true));

        UUID businessId = idOf(createBusiness(bearer, "Written Co"));

        send(getRequest(BUSINESSES_URL + "/" + businessId), bearer, null).andExpect(status().isOk());
        send(post(BUSINESSES_URL + "/" + businessId + "/deactivate"), bearer, null).andExpect(status().isOk());
    }

    // The contacts of a business need the Contacts page, not only the Businesses page.
    @Test
    void contactsOfBusiness_whenMemberHasOnlyBusinessesRight_areForbidden() throws Exception {
        Workspace workspace = createWorkspace("Pages Apart Workspace");
        UUID businessId = idOf(createBusiness(workspace.adminBearer(), "Apart Co"));
        createContact(workspace.adminBearer(), businessId, "Hidden Person");
        String businessesOnly = memberBearer(workspace.tenantId(), grant("BUSINESSES", true, true));
        String contactsOnly = memberBearer(workspace.tenantId(), grant("CONTACTS", true, false));

        send(getRequest(BUSINESSES_URL + "/" + businessId + "/contacts"), businessesOnly, null)
                .andExpect(status().isForbidden());
        send(getRequest(CONTACTS_URL), businessesOnly, null).andExpect(status().isForbidden());
        send(getRequest(BUSINESSES_URL + "/" + businessId + "/contacts"), contactsOnly, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        send(getRequest(BUSINESSES_URL + "/" + businessId), contactsOnly, null).andExpect(status().isForbidden());
    }

    // Read only on Contacts: reads work, create, edit and delete are 403.
    @Test
    void contactEndpoints_whenMemberCanOnlyRead_allowReadsAndRefuseChanges() throws Exception {
        Workspace workspace = createWorkspace("Contact Read Workspace");
        UUID businessId = idOf(createBusiness(workspace.adminBearer(), "Contact Read Co"));
        UUID contactId = idOf(createContact(workspace.adminBearer(), businessId, "Readable Person"));
        String bearer = memberBearer(workspace.tenantId(), grant("CONTACTS", true, false));
        String url = CONTACTS_URL + "/" + contactId;
        Map<String, Object> edit = contactFields(null, "Changed");
        edit.put("active", true);
        edit.put("emailUnsubscribed", false);
        edit.put("version", 0);

        send(getRequest(CONTACTS_URL), bearer, null).andExpect(status().isOk());
        send(getRequest(url), bearer, null).andExpect(status().isOk());
        send(post(CONTACTS_URL), bearer, json(contactFields(businessId, "New"))).andExpect(status().isForbidden());
        send(patchRequest(url), bearer, json(edit)).andExpect(status().isForbidden());
        send(deleteRequest(url), bearer, null).andExpect(status().isForbidden());

        send(getRequest(url), workspace.adminBearer(), null).andExpect(jsonPath("$.fullName").value("Readable Person"));
    }

    // No right on Contacts at all: 403 everywhere; a request with no token is 401.
    @Test
    void contactEndpoints_whenMemberHasNoRightOrNoToken_areRefused() throws Exception {
        Workspace workspace = createWorkspace("Contact None Workspace");
        UUID businessId = idOf(createBusiness(workspace.adminBearer(), "None Co"));
        UUID contactId = idOf(createContact(workspace.adminBearer(), businessId, "Any Person"));
        String bearer = memberBearer(workspace.tenantId(), grant("BUSINESSES", true, true));

        send(getRequest(CONTACTS_URL + "/" + contactId), bearer, null).andExpect(status().isForbidden());
        send(deleteRequest(CONTACTS_URL + "/" + contactId), bearer, null).andExpect(status().isForbidden());
        mockMvc.perform(getRequest(CONTACTS_URL)).andExpect(status().isUnauthorized());
        mockMvc.perform(getRequest(BUSINESSES_URL)).andExpect(status().isUnauthorized());
    }
}
