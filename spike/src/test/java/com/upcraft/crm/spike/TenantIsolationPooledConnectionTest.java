package com.upcraft.crm.spike;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import com.zaxxer.hikari.HikariDataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * AC-6: a pooled connection is reused by different tenants. With a pool of exactly one connection,
 * tenant B's transaction runs on the very connection tenant A just used, and must see none of A's
 * context.
 */
class TenantIsolationPooledConnectionTest extends AbstractTenancySpikeTest {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // Same backend process id proves the same connection served both tenants; B sees only B's rows.
    @Test
    void secondTenantTransaction_whenConnectionIsReused_seesOnlyItsOwnRowsAndNoLeftoverSetting() throws SQLException {
        UUID tenantAIdentifier = createTenant("tenant-a");
        UUID tenantBIdentifier = createTenant("tenant-b");
        UUID noteAIdentifier = insertNoteAsSuperuser(tenantAIdentifier, "note of A");
        UUID noteBIdentifier = insertNoteAsSuperuser(tenantBIdentifier, "note of B");

        Integer backendProcessForA = callAsTenant(tenantAIdentifier, this::readBackendProcessIdentifier);
        List<UUID> identifiersSeenByB = callAsTenant(tenantBIdentifier,
                () -> jdbcTemplate.queryForList("select id from spike_note", UUID.class));
        Integer backendProcessForB = callAsTenant(tenantBIdentifier, this::readBackendProcessIdentifier);

        assertThat(dataSource.unwrap(HikariDataSource.class).getMaximumPoolSize()).isEqualTo(1);
        assertThat(backendProcessForA).isEqualTo(backendProcessForB);
        assertThat(identifiersSeenByB).contains(noteBIdentifier).doesNotContain(noteAIdentifier);
    }

    // Once the transaction is over, the tenant setting is empty on the connection that goes back to the pool.
    @Test
    void connectionAfterTransaction_whenTenantTransactionEnded_hasNoTenantSetting() {
        UUID tenantAIdentifier = createTenant("tenant-a");
        callAsTenant(tenantAIdentifier, this::readBackendProcessIdentifier);

        String leftoverSetting = jdbcTemplate.queryForObject(
                "select current_setting('app.tenant_id', true)", String.class);

        assertThat(leftoverSetting).isNullOrEmpty();
    }

    /** Reads the PostgreSQL backend process id, which identifies the physical connection. */
    private Integer readBackendProcessIdentifier() {
        return jdbcTemplate.queryForObject("select pg_backend_pid()", Integer.class);
    }
}
