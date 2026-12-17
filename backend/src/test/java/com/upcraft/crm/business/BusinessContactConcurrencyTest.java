package com.upcraft.crm.business;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.upcraft.crm.business.support.AbstractCrmIntegrationTest;

/**
 * Security review finding: a business must not be deleted while a contact is being added to it. Adding a contact and
 * deleting its business at the same moment must end one way or the other, never with a live contact under a deleted
 * business.
 */
class BusinessContactConcurrencyTest extends AbstractCrmIntegrationTest {

    private static final int ROUNDS = 15;

    // Each round adds a contact and deletes the business at once; either the contact wins (the delete is refused with
    // 409) or the delete wins (the contact is refused with 404), and no contact is left under a deleted business.
    @Test
    void createContactAndDeleteBusiness_whenRunTogether_neverLeaveAContactUnderADeletedBusiness() throws Exception {
        Workspace workspace = createWorkspace("Concurrency Workspace");
        String bearer = workspace.adminBearer();

        for (int round = 0; round < ROUNDS; round++) {
            UUID businessId = idOf(createBusiness(bearer, "Racing Co " + round));
            List<Callable<Integer>> requests = List.of(
                    () -> statusOf(post(CONTACTS_URL), bearer, json(contactFields(businessId, "Racing Person"))),
                    () -> statusOf(deleteRequest(BUSINESSES_URL + "/" + businessId), bearer, null));

            List<Integer> statuses = runInParallel(requests);

            boolean contactWon = statuses.get(0) == HttpStatus.CREATED.value();
            boolean deleteWon = statuses.get(1) == HttpStatus.NO_CONTENT.value();
            assertThat(contactWon).as("round %d statuses %s", round, statuses).isNotEqualTo(deleteWon);
            assertThat(statuses.get(contactWon ? 1 : 0)).isIn(HttpStatus.CONFLICT.value(),
                    HttpStatus.NOT_FOUND.value());
        }

        assertThat(readSuperuserString("select count(*) from contact c join business b on b.id = c.business_id "
                + "where c.tenant_id = ? and c.status <> 9 and b.status = 9", workspace.tenantId())).isEqualTo("0");
    }
}
