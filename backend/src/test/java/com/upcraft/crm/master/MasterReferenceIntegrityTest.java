package com.upcraft.crm.master;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.SQLException;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.upcraft.crm.master.support.AbstractMasterIntegrationTest;

/**
 * MD-4 (ADR-0016): a table that refers to a list item through the composite key (item id, business id, list code) is
 * refused by the database when the row points at an item of another list or of another business. This also proves the
 * assumption of ADR-0016 that a foreign key may use a stored generated column holding the constant list code. The
 * probe table is created and dropped by the test; its business column is not named {@code tenant_id}, so the catalog
 * guard of the other tests never sees it.
 */
class MasterReferenceIntegrityTest extends AbstractMasterIntegrationTest {

    private static final String CREATE_PROBE_TABLE_SQL = "create table md_probe ("
            + "id uuid primary key, "
            + "owning_business_id uuid not null references tenant (id), "
            + "status_item_id uuid not null, "
            + "status_type_code varchar(60) generated always as ('INQUIRY_STATUS') stored, "
            + "constraint fk_md_probe_status foreign key (status_item_id, owning_business_id, status_type_code) "
            + "references master_item (id, tenant_id, type_code))";
    private static final String INSERT_PROBE_ROW_SQL =
            "insert into md_probe (id, owning_business_id, status_item_id) values (?, ?, ?)";

    // MD-4: the right list and the right business are accepted; the wrong list and the wrong business are refused.
    @Test
    void referencingRow_toAnItemOfAnotherListOrBusiness_isRefusedByTheDatabase() throws Exception {
        Workspace businessA = createSeededWorkspace("Integrity A");
        Workspace businessB = createSeededWorkspace("Integrity B");
        UUID statusOfA = UUID.fromString(findItem(businessA.adminBearer(), STATUS_LIST, "NEW").get("id").asString());
        UUID statusOfB = UUID.fromString(findItem(businessB.adminBearer(), STATUS_LIST, "NEW").get("id").asString());
        UUID queryTypeOfA = UUID.fromString(
                findItem(businessA.adminBearer(), QUERY_TYPE_LIST, "GENERAL").get("id").asString());
        executeSuperuserUpdate("drop table if exists md_probe");
        executeSuperuserUpdate(CREATE_PROBE_TABLE_SQL);
        try {
            executeSuperuserUpdate(INSERT_PROBE_ROW_SQL, UUID.randomUUID(), businessA.tenantId(), statusOfA);
            assertThat(readSuperuserString("select count(*)::text from md_probe")).isEqualTo("1");

            assertThatThrownBy(() -> executeSuperuserUpdate(INSERT_PROBE_ROW_SQL, UUID.randomUUID(),
                    businessA.tenantId(), queryTypeOfA)).hasRootCauseInstanceOf(SQLException.class)
                    .hasStackTraceContaining("foreign key constraint");
            assertThatThrownBy(() -> executeSuperuserUpdate(INSERT_PROBE_ROW_SQL, UUID.randomUUID(),
                    businessA.tenantId(), statusOfB)).hasStackTraceContaining("foreign key constraint");
            assertThatThrownBy(() -> executeSuperuserUpdate(INSERT_PROBE_ROW_SQL, UUID.randomUUID(),
                    businessB.tenantId(), statusOfA)).hasStackTraceContaining("foreign key constraint");
            assertThat(readSuperuserString("select count(*)::text from md_probe")).isEqualTo("1");
        } finally {
            executeSuperuserUpdate("drop table if exists md_probe");
        }
    }
}
