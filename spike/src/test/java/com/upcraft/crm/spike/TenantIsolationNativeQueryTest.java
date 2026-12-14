package com.upcraft.crm.spike;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.upcraft.crm.spike.note.SpikeNoteEntity;
import com.upcraft.crm.spike.note.SpikeNoteRepository;

/**
 * AC-3: when code forgets the tenant filter (native SQL, JDBC), Hibernate cannot help, so the
 * database policy alone must keep tenant A away from tenant B's rows.
 */
class TenantIsolationNativeQueryTest extends AbstractTenancySpikeTest {

    @Autowired
    private SpikeNoteRepository spikeNoteRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // A native repository query has no tenant predicate, yet only tenant A's rows come back.
    @Test
    void nativeRepositoryQuery_whenNoTenantFilterInSql_returnsOnlyCurrentTenantRows() {
        UUID tenantAIdentifier = createTenant("tenant-a");
        UUID tenantBIdentifier = createTenant("tenant-b");
        UUID noteAIdentifier = insertNoteAsSuperuser(tenantAIdentifier, "note of A");
        UUID noteBIdentifier = insertNoteAsSuperuser(tenantBIdentifier, "note of B");

        List<UUID> visibleIdentifiers = callAsTenant(tenantAIdentifier,
                () -> spikeNoteRepository.findAllWithNativeQueryAndNoTenantFilter().stream()
                        .map(SpikeNoteEntity::getId).toList());

        assertThat(visibleIdentifiers).contains(noteAIdentifier).doesNotContain(noteBIdentifier);
    }

    // Plain JDBC with no filter: the policy limits the result to tenant A.
    @Test
    void jdbcSelect_whenNoTenantFilterInSql_returnsOnlyCurrentTenantRows() {
        UUID tenantAIdentifier = createTenant("tenant-a");
        UUID tenantBIdentifier = createTenant("tenant-b");
        UUID noteAIdentifier = insertNoteAsSuperuser(tenantAIdentifier, "note of A");
        UUID noteBIdentifier = insertNoteAsSuperuser(tenantBIdentifier, "note of B");

        List<UUID> visibleIdentifiers = callAsTenant(tenantAIdentifier,
                () -> jdbcTemplate.queryForList("select id from spike_note", UUID.class));

        assertThat(visibleIdentifiers).contains(noteAIdentifier).doesNotContain(noteBIdentifier);
    }

    // A JDBC update and delete by id, with no tenant filter, change zero rows of tenant B.
    @Test
    void jdbcUpdateAndDelete_whenTargetingOtherTenantRow_changeZeroRows() {
        UUID tenantAIdentifier = createTenant("tenant-a");
        UUID tenantBIdentifier = createTenant("tenant-b");
        UUID noteBIdentifier = insertNoteAsSuperuser(tenantBIdentifier, "note of B");

        Integer updatedRowCount = callAsTenant(tenantAIdentifier,
                () -> jdbcTemplate.update("update spike_note set title = 'hacked' where id = ?", noteBIdentifier));
        Integer deletedRowCount = callAsTenant(tenantAIdentifier,
                () -> jdbcTemplate.update("delete from spike_note where id = ?", noteBIdentifier));

        assertThat(updatedRowCount).isZero();
        assertThat(deletedRowCount).isZero();
        assertThat(readNoteColumnAsSuperuser("title", noteBIdentifier)).isEqualTo("note of B");
    }
}
