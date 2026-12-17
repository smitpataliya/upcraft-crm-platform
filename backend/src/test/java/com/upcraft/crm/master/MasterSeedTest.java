package com.upcraft.crm.master;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.upcraft.crm.iam.model.ProvisionBusinessRequest;
import com.upcraft.crm.iam.model.ProvisionedBusiness;
import com.upcraft.crm.iam.service.ProvisioningService;
import com.upcraft.crm.master.service.MasterBackfillService;
import com.upcraft.crm.master.support.AbstractMasterIntegrationTest;

/**
 * MD-1 and MD-2 (docs/plans/17-12-2026 - upcraft-crm-platform_inquiry-vertical-slice_plan.md): a new business gets
 * every system item when it is provisioned, and the start-up backfill gives existing businesses what they lack
 * without overwriting an edit and without repeating itself.
 */
class MasterSeedTest extends AbstractMasterIntegrationTest {

    @Autowired
    private ProvisioningService provisioningService;

    @Autowired
    private MasterBackfillService masterBackfillService;

    // MD-1: provisioning commits the business together with all system items of the five lists.
    @Test
    void provisioning_seedsAllFiveLists() {
        String businessSlug = "md-" + UUID.randomUUID().toString().substring(0, 12);

        ProvisionedBusiness provisionedBusiness = provisioningService.provisionBusiness(
                new ProvisionBusinessRequest("Seed Provisioned Ltd", businessSlug, "Seed Buyer", uniqueEmail()));

        UUID tenantId = provisionedBusiness.tenantId();
        assertThat(countStoredItems(tenantId, "INQUIRY_STATUS")).isEqualTo(5);
        assertThat(countStoredItems(tenantId, "INQUIRY_QUERY_TYPE")).isEqualTo(5);
        assertThat(countStoredItems(tenantId, "FOLLOW_UP_MODE")).isEqualTo(7);
        assertThat(countStoredItems(tenantId, "COMMUNICATION_TYPE")).isEqualTo(5);
        assertThat(countStoredItems(tenantId, "COMMUNICATION_OUTCOME")).isEqualTo(9);
        assertThat(readSuperuserString("select count(*)::text from master_item where tenant_id = ? and not is_system",
                tenantId)).isEqualTo("0");
        assertThat(readSuperuserString("select count(*)::text from audit_log where tenant_id = ? "
                + "and action = 'MASTER_ITEMS_SEEDED'", tenantId)).isEqualTo("1");
    }

    // MD-2: the backfill fills a business that has no items, keeps an edited label, and a second run changes nothing.
    @Test
    void backfill_idempotent_keepsEdits() throws Exception {
        Workspace workspace = createWorkspace("Backfill Workspace");
        UUID tenantId = workspace.tenantId();
        assertThat(countAllStoredItems(tenantId)).isZero();

        assertThat(masterBackfillService.backfillAllBusinesses()).isZero();

        assertThat(countAllStoredItems(tenantId)).isEqualTo(SYSTEM_ITEM_TOTAL);
        executeSuperuserUpdate("update master_item set label = 'Renamed by the business' "
                + "where tenant_id = ? and type_code = 'INQUIRY_STATUS' and code = 'NEW'", tenantId);

        assertThat(masterBackfillService.backfillAllBusinesses()).isZero();

        assertThat(countAllStoredItems(tenantId)).isEqualTo(SYSTEM_ITEM_TOTAL);
        assertThat(readSuperuserString("select label from master_item where tenant_id = ? "
                + "and type_code = 'INQUIRY_STATUS' and code = 'NEW'", tenantId)).isEqualTo("Renamed by the business");
        assertThat(readSuperuserString("select count(*)::text from audit_log where tenant_id = ? "
                + "and action = 'MASTER_ITEMS_SEEDED'", tenantId)).isEqualTo("1");
    }

    /**
     * Counts every stored item of a workspace, over all lists.
     */
    private int countAllStoredItems(UUID tenantId) {
        return Integer.parseInt(readSuperuserString(
                "select count(*)::text from master_item where tenant_id = ?", tenantId));
    }
}
