package com.upcraft.crm.spike;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import com.upcraft.crm.spike.note.SpikeNoteEntity;
import com.upcraft.crm.spike.note.SpikeNoteRepository;

/**
 * AC-4: with no tenant set, the system must fail closed. At the database that means zero rows and
 * rejected inserts; at the Hibernate layer it means an explicit error, not an empty page.
 */
class TenantIsolationFailClosedTest extends AbstractTenancySpikeTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SpikeNoteRepository spikeNoteRepository;

    // Rows exist, but a connection with no tenant setting sees none of them.
    @Test
    void jdbcSelect_whenNoTenantIsSet_returnsZeroRows() {
        UUID tenantAIdentifier = createTenant("tenant-a");
        insertNoteAsSuperuser(tenantAIdentifier, "note of A");

        Integer visibleRowCount = jdbcTemplate.queryForObject("select count(*) from spike_note", Integer.class);

        assertThat(visibleRowCount).isZero();
    }

    // An insert with no tenant setting is rejected by the policy.
    @Test
    void jdbcInsert_whenNoTenantIsSet_isRejected() {
        UUID tenantAIdentifier = createTenant("tenant-a");

        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into spike_note (id, tenant_id, title) values (?, ?, 'x')",
                UUID.randomUUID(), tenantAIdentifier))
                .isInstanceOf(DataAccessException.class);
    }

    // With no tenant bound, a repository read returns nothing even though rows exist.
    @Test
    void repositoryRead_whenNoTenantIsBound_returnsEmptyList() {
        UUID tenantAIdentifier = createTenant("tenant-a");
        insertNoteAsSuperuser(tenantAIdentifier, "note of A");

        List<SpikeNoteEntity> visibleNotes =
                transactionTemplate.execute(transactionStatus -> spikeNoteRepository.findAll());

        assertThat(visibleNotes).isEmpty();
    }

    // With no tenant bound, a repository save is rejected (the sentinel tenant does not exist).
    @Test
    void repositorySave_whenNoTenantIsBound_isRejected() {
        SpikeNoteEntity orphanNote = new SpikeNoteEntity();
        orphanNote.setTitle("orphan");

        assertThatThrownBy(() -> transactionTemplate.execute(
                transactionStatus -> spikeNoteRepository.saveAndFlush(orphanNote)))
                .isInstanceOf(RuntimeException.class);
    }
}
