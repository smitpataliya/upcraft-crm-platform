package com.upcraft.crm.business;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

import com.upcraft.crm.business.support.AbstractCrmIntegrationTest;

/**
 * BC-14: a workspace cannot hold more businesses or contacts than the configured limit, and one workspace's rows
 * never count against another's. The limits are lowered to two for this test class.
 */
@TestPropertySource(properties = {"crm.business.max-businesses-per-tenant=2", "crm.contact.max-contacts-per-tenant=2"})
class BusinessContactLimitsTest extends AbstractCrmIntegrationTest {

    // The third business and the third contact are refused with 409; another workspace is not affected.
    @Test
    void create_whenLimitIsReached_isRefusedForThatWorkspaceOnly() throws Exception {
        Workspace full = createWorkspace("Full Workspace");
        Workspace other = createWorkspace("Other Workspace");
        String bearer = full.adminBearer();
        createBusiness(bearer, "One");
        UUID secondBusiness = idOf(createBusiness(bearer, "Two"));
        createContact(bearer, secondBusiness, "First Person");
        createContact(bearer, secondBusiness, "Second Person");

        send(post(BUSINESSES_URL), bearer, json(businessFields("Three")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("BUSINESS_LIMIT_REACHED"));
        send(post(CONTACTS_URL), bearer, json(contactFields(secondBusiness, "Third Person")))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONTACT_LIMIT_REACHED"));

        send(post(BUSINESSES_URL), other.adminBearer(), json(businessFields("Fine Elsewhere")))
                .andExpect(status().isCreated());
    }
}
