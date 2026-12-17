package com.upcraft.crm.master;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import jakarta.persistence.EntityManagerFactory;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.upcraft.crm.master.dto.response.MasterItemResponseDTO;
import com.upcraft.crm.master.service.MasterItemService;
import com.upcraft.crm.master.support.AbstractMasterIntegrationTest;

/**
 * MD-8: reading a list is one item query plus one definition lookup however many items it holds (no query per item),
 * and the items come back in display order. Counted with Hibernate's statistics, which this class switches on.
 */
class MasterQueryCountTest extends AbstractMasterIntegrationTest {

    private static final int EXTRA_ITEM_COUNT = 60;
    // Three statements however long the list: the tenant binding (set_config) that opens every transaction, the list
    // definition lookup, and the one query for all items.
    private static final int MAXIMUM_STATEMENTS_FOR_ONE_LIST_READ = 3;

    @Autowired
    private MasterItemService masterItemService;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    /**
     * Switches Hibernate's statistics on for this class's application context.
     *
     * @param dynamicPropertyRegistry registry that receives the setting
     */
    @DynamicPropertySource
    static void registerStatisticsProperty(DynamicPropertyRegistry dynamicPropertyRegistry) {
        dynamicPropertyRegistry.add("spring.jpa.properties.hibernate.generate_statistics", () -> "true");
    }

    // MD-8: a list of 65 items is read with at most three statements and is sorted by sort order.
    @Test
    void listItems_withManyItems_usesAFixedNumberOfStatementsAndIsOrdered() throws Exception {
        Workspace workspace = createSeededWorkspace("Query Count Workspace");
        for (int itemNumber = 1; itemNumber <= EXTRA_ITEM_COUNT; itemNumber++) {
            send(post(itemsUrl(QUERY_TYPE_LIST)), workspace.adminBearer(), json(itemFields("Bulk " + itemNumber)))
                    .andExpect(status().isCreated());
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();

        List<MasterItemResponseDTO> items = tenantTaskRunner.callAs(workspace.tenantId(),
                () -> masterItemService.listItems(QUERY_TYPE_LIST, null));

        assertThat(items).hasSize(5 + EXTRA_ITEM_COUNT);
        assertThat(statistics.getPrepareStatementCount()).isLessThanOrEqualTo(MAXIMUM_STATEMENTS_FOR_ONE_LIST_READ);
        assertThat(items).extracting(MasterItemResponseDTO::sortOrder).isSorted();
    }
}
