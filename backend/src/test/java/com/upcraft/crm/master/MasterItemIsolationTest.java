package com.upcraft.crm.master;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.master.entity.MasterItemEntity;
import com.upcraft.crm.master.repository.MasterItemRepository;
import com.upcraft.crm.master.support.AbstractMasterIntegrationTest;

/**
 * MD-3: one business can never see or change the list items of another, through the endpoints, through the repository
 * and through a native query. Two businesses, both seeded.
 */
class MasterItemIsolationTest extends AbstractMasterIntegrationTest {

    @Autowired
    private MasterItemRepository masterItemRepository;

    @Autowired
    private EntityManager entityManager;

    // MD-3: A's list shows only A's five statuses, none of B's ids.
    @Test
    void list_showsOnlyTheOwnBusinessItems() throws Exception {
        Workspace businessA = createSeededWorkspace("Isolation A");
        Workspace businessB = createSeededWorkspace("Isolation B");

        JsonNode itemsOfA = readBody(send(getRequest(itemsUrl(STATUS_LIST)), businessA.adminBearer(), null)
                .andExpect(status().isOk()).andReturn());

        assertThat(itemsOfA).hasSize(5);
        List<String> idsOfB = new ArrayList<>();
        JsonNode itemsOfB = readBody(send(getRequest(itemsUrl(STATUS_LIST)), businessB.adminBearer(), null)
                .andExpect(status().isOk()).andReturn());
        itemsOfB.forEach(item -> idsOfB.add(item.get("id").asString()));
        itemsOfA.forEach(item -> assertThat(idsOfB).doesNotContain(item.get("id").asString()));
    }

    // MD-3: A cannot change, deactivate or delete B's item; to A it simply does not exist.
    @Test
    void change_ofAnotherBusinessItem_isNotFound() throws Exception {
        Workspace businessA = createSeededWorkspace("Isolation Change A");
        Workspace businessB = createSeededWorkspace("Isolation Change B");
        JsonNode itemOfB = findItem(businessB.adminBearer(), STATUS_LIST, "NEW");
        String itemOfBUrl = itemsUrl(STATUS_LIST) + "/" + itemOfB.get("id").asString();

        send(patchRequest(itemOfBUrl), businessA.adminBearer(), json(updateFieldsOf(itemOfB)))
                .andExpect(status().isNotFound());
        send(post(itemOfBUrl + "/deactivate"), businessA.adminBearer(), null).andExpect(status().isNotFound());
        send(deleteRequest(itemOfBUrl), businessA.adminBearer(), null).andExpect(status().isNotFound());

        assertThat(readSuperuserString("select (is_active and version = 0 and deleted_at is null)::text "
                + "from master_item where id = ?::uuid", itemOfB.get("id").asString())).isEqualTo("true");
    }

    // MD-3: the item exists for A under the right list only; a mismatched list code is not found either.
    @Test
    void get_withTheWrongListCode_isNotFound() throws Exception {
        Workspace businessA = createSeededWorkspace("Isolation List Code");
        JsonNode statusItem = findItem(businessA.adminBearer(), STATUS_LIST, "NEW");

        send(deleteRequest(itemsUrl(QUERY_TYPE_LIST) + "/" + statusItem.get("id").asString()),
                businessA.adminBearer(), null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
    }

    // MD-3: the repository (Hibernate tenant filter) returns only the bound business's rows.
    @Test
    void repository_returnsOnlyTheBoundBusinessRows() throws Exception {
        Workspace businessA = createSeededWorkspace("Isolation Repository A");
        createSeededWorkspace("Isolation Repository B");

        List<MasterItemEntity> itemsSeenByA = callAsTenant(businessA.tenantId(), () -> masterItemRepository.findAll());

        assertThat(itemsSeenByA).hasSize(SYSTEM_ITEM_TOTAL);
        assertThat(itemsSeenByA).allSatisfy(item -> assertThat(item.getTenantId()).isEqualTo(businessA.tenantId()));
    }

    // MD-3: even a native query (no Hibernate filter) sees only the bound business, because the database filters;
    // with no business bound it sees nothing.
    @Test
    void nativeQuery_isFilteredByTheDatabase() throws Exception {
        Workspace businessA = createSeededWorkspace("Isolation Native A");
        createSeededWorkspace("Isolation Native B");

        Number countSeenByA = callAsTenant(businessA.tenantId(), () -> (Number) entityManager
                .createNativeQuery("select count(*) from master_item").getSingleResult());
        Number countSeenWithoutBusiness = transactionTemplate.execute(transactionStatus -> (Number) entityManager
                .createNativeQuery("select count(*) from master_item").getSingleResult());

        assertThat(countSeenByA.intValue()).isEqualTo(SYSTEM_ITEM_TOTAL);
        assertThat(countSeenWithoutBusiness.intValue()).isZero();
    }

    // MD-3: the database refuses a row that names another business than the one bound to the transaction.
    @Test
    void insert_forAnotherBusiness_isRefusedByTheDatabase() throws Exception {
        Workspace businessA = createSeededWorkspace("Isolation Insert A");
        Workspace businessB = createSeededWorkspace("Isolation Insert B");

        assertThatThrownBy(() -> callAsTenant(businessA.tenantId(),
                () -> entityManager.createNativeQuery("insert into master_item (id, tenant_id, type_code, code, "
                        + "label, sort_order) values (?1, ?2, 'INQUIRY_QUERY_TYPE', 'SNEAKY', 'Sneaky', 1)")
                        .setParameter(1, UUID.randomUUID()).setParameter(2, businessB.tenantId()).executeUpdate()))
                .hasStackTraceContaining("row-level security");
    }
}
