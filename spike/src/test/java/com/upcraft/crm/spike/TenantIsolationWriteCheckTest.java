package com.upcraft.crm.spike;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * AC-5: a write for another tenant must be rejected by the database (the WITH CHECK part of the
 * policy), even if application code names the wrong tenant id.
 */
class TenantIsolationWriteCheckTest extends AbstractTenancySpikeTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // Bound to tenant A, inserting a row that claims tenant B must fail and leave no row behind.
    @Test
    void jdbcInsert_whenRowNamesOtherTenant_isRejectedAndStoresNothing() {
        UUID tenantAIdentifier = createTenant("tenant-a");
        UUID tenantBIdentifier = createTenant("tenant-b");
        UUID forgedNoteIdentifier = UUID.randomUUID();

        assertThatThrownBy(() -> callAsTenant(tenantAIdentifier, () -> jdbcTemplate.update(
                "insert into spike_note (id, tenant_id, title) values (?, ?, 'forged')",
                forgedNoteIdentifier, tenantBIdentifier)))
                .isInstanceOf(DataAccessException.class);

        assertThat(readNoteColumnAsSuperuser("title", forgedNoteIdentifier)).isNull();
    }

    // Bound to tenant A, moving A's own row to tenant B is rejected as well.
    @Test
    void jdbcUpdate_whenMovingRowToOtherTenant_isRejected() {
        UUID tenantAIdentifier = createTenant("tenant-a");
        UUID tenantBIdentifier = createTenant("tenant-b");
        UUID noteAIdentifier = insertNoteAsSuperuser(tenantAIdentifier, "note of A");

        assertThatThrownBy(() -> callAsTenant(tenantAIdentifier, () -> jdbcTemplate.update(
                "update spike_note set tenant_id = ? where id = ?", tenantBIdentifier, noteAIdentifier)))
                .isInstanceOf(DataAccessException.class);

        assertThat(readNoteColumnAsSuperuser("tenant_id", noteAIdentifier)).isEqualTo(tenantAIdentifier.toString());
    }
}
