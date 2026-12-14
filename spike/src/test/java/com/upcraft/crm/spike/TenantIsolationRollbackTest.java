package com.upcraft.crm.spike;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * AC-7: when a tenant's transaction fails and rolls back, nothing of it may remain: not the data,
 * and not the tenant setting on the connection.
 */
class TenantIsolationRollbackTest extends AbstractTenancySpikeTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // The insert is undone and the next user of the connection finds no tenant setting.
    @Test
    void failedTenantTransaction_whenRolledBack_leavesNoRowAndNoSetting() {
        UUID tenantAIdentifier = createTenant("tenant-a");
        UUID rolledBackNoteIdentifier = UUID.randomUUID();

        assertThatThrownBy(() -> callAsTenant(tenantAIdentifier,
                () -> insertNoteThenFail(tenantAIdentifier, rolledBackNoteIdentifier)))
                .hasMessageContaining("forced rollback");

        assertThat(readNoteColumnAsSuperuser("title", rolledBackNoteIdentifier)).isNull();
        assertThat(jdbcTemplate.queryForObject("select current_setting('app.tenant_id', true)", String.class))
                .isNullOrEmpty();
    }

    /** Inserts a row for the tenant and then throws, so the surrounding transaction rolls back. */
    private Object insertNoteThenFail(UUID tenantIdentifier, UUID noteIdentifier) {
        jdbcTemplate.update("insert into spike_note (id, tenant_id, title) values (?, ?, 'will vanish')",
                noteIdentifier, tenantIdentifier);
        throw new IllegalStateException("forced rollback");
    }
}
