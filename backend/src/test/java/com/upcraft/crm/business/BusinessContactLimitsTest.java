package com.upcraft.crm.business;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.TestPropertySource;

import com.upcraft.crm.business.support.AbstractCrmIntegrationTest;

/**
 * BC-14: a workspace cannot hold more businesses or contacts than the configured limit, and one workspace's rows
 * never count against another's. The limits are lowered to two for this test class.
 */
@TestPropertySource(properties = {"crm.business.max-businesses-per-tenant=2", "crm.contact.max-contacts-per-tenant=2"})
class BusinessContactLimitsTest extends AbstractCrmIntegrationTest {

    private static final int PARALLEL_REQUESTS = 6;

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

    // Security review finding: six creates sent at the same moment must still stop at the limit of two.
    @Test
    void create_whenManyRequestsRunTogether_neverExceedsTheLimit() throws Exception {
        Workspace workspace = createWorkspace("Parallel Workspace");
        String bearer = workspace.adminBearer();
        UUID firstBusiness = idOf(createBusiness(bearer, "Parallel Home"));

        List<Callable<Integer>> businessRequests = new ArrayList<>();
        List<Callable<Integer>> contactRequests = new ArrayList<>();
        for (int request = 0; request < PARALLEL_REQUESTS; request++) {
            String businessName = "Parallel Business " + request;
            String contactName = "Parallel Person " + request;
            businessRequests.add(() -> statusOf(post(BUSINESSES_URL), bearer, json(businessFields(businessName))));
            contactRequests.add(
                    () -> statusOf(post(CONTACTS_URL), bearer, json(contactFields(firstBusiness, contactName))));
        }

        List<Integer> businessStatuses = runInParallel(businessRequests);
        List<Integer> contactStatuses = runInParallel(contactRequests);

        assertThat(businessStatuses).filteredOn(status -> status == HttpStatus.CREATED.value()).hasSize(1);
        assertThat(contactStatuses).filteredOn(status -> status == HttpStatus.CREATED.value()).hasSize(2);
        assertThat(readSuperuserString("select count(*) from business where tenant_id = ?", workspace.tenantId()))
                .isEqualTo("2");
        assertThat(readSuperuserString("select count(*) from contact where tenant_id = ?", workspace.tenantId()))
                .isEqualTo("2");
    }
}
