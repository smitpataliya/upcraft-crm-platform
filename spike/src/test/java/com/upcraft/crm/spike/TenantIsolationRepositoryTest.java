package com.upcraft.crm.spike;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.upcraft.crm.spike.note.SpikeNoteEntity;
import com.upcraft.crm.spike.note.SpikeNoteRepository;

/**
 * AC-2: through Spring Data repositories (Hibernate @TenantId plus Row-Level Security), tenant A
 * can never read, update or delete tenant B's rows.
 */
class TenantIsolationRepositoryTest extends AbstractTenancySpikeTest {

    @Autowired
    private SpikeNoteRepository spikeNoteRepository;

    // findAll as tenant A returns A's note and never B's.
    @Test
    void findAll_whenTwoTenantsHaveNotes_returnsOnlyCurrentTenantNotes() {
        UUID tenantAIdentifier = createTenant("tenant-a");
        UUID tenantBIdentifier = createTenant("tenant-b");
        UUID noteAIdentifier = insertNoteAsSuperuser(tenantAIdentifier, "note of A");
        UUID noteBIdentifier = insertNoteAsSuperuser(tenantBIdentifier, "note of B");

        List<UUID> visibleIdentifiers = callAsTenant(tenantAIdentifier,
                () -> spikeNoteRepository.findAll().stream().map(SpikeNoteEntity::getId).toList());

        assertThat(visibleIdentifiers).contains(noteAIdentifier).doesNotContain(noteBIdentifier);
    }

    // Looking up tenant B's note by its id while bound to tenant A finds nothing.
    @Test
    void findById_whenNoteBelongsToOtherTenant_returnsEmpty() {
        UUID tenantAIdentifier = createTenant("tenant-a");
        UUID tenantBIdentifier = createTenant("tenant-b");
        UUID noteBIdentifier = insertNoteAsSuperuser(tenantBIdentifier, "note of B");

        Optional<SpikeNoteEntity> foundNote = callAsTenant(tenantAIdentifier,
                () -> spikeNoteRepository.findById(noteBIdentifier));

        assertThat(foundNote).isEmpty();
    }

    // A JPQL update and delete aimed at tenant B's note while bound to tenant A change zero rows.
    @Test
    void jpqlUpdateAndDelete_whenTargetingOtherTenantNote_changeNothing() {
        UUID tenantAIdentifier = createTenant("tenant-a");
        UUID tenantBIdentifier = createTenant("tenant-b");
        UUID noteBIdentifier = insertNoteAsSuperuser(tenantBIdentifier, "note of B");

        Integer updatedRowCount = callAsTenant(tenantAIdentifier,
                () -> spikeNoteRepository.updateTitleByIdentifier(noteBIdentifier, "hacked"));
        Integer deletedRowCount = callAsTenant(tenantAIdentifier,
                () -> spikeNoteRepository.deleteByIdentifier(noteBIdentifier));

        assertThat(updatedRowCount).isZero();
        assertThat(deletedRowCount).isZero();
        assertThat(readNoteColumnAsSuperuser("title", noteBIdentifier)).isEqualTo("note of B");
    }

    // An insert through the repository is stamped with the bound tenant, not a value from the caller.
    @Test
    void save_whenTenantIsBound_stampsTenantIdentifierOnTheRow() {
        UUID tenantAIdentifier = createTenant("tenant-a");
        SpikeNoteEntity newNote = new SpikeNoteEntity();
        newNote.setTitle("fresh note");

        UUID savedNoteIdentifier = callAsTenant(tenantAIdentifier, () -> spikeNoteRepository.save(newNote).getId());

        assertThat(readNoteColumnAsSuperuser("tenant_id", savedNoteIdentifier))
                .isEqualTo(tenantAIdentifier.toString());
    }
}
