package com.upcraft.crm.spike;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.upcraft.crm.spike.note.SpikeNoteEntity;
import com.upcraft.crm.spike.note.SpikeNoteRepository;

/**
 * S6: Hibernate on Spring Boot 4 must generate time-ordered version 7 ids, as ADR decisions assume.
 * If it does not, the plan falls back to a small tested generator in the application.
 */
class UuidVersionSevenTest extends AbstractTenancySpikeTest {

    private static final int NOTE_COUNT = 20;
    private static final long ALLOWED_CLOCK_DIFFERENCE_MILLIS = 60_000L;
    private static final int TIMESTAMP_SHIFT_BITS = 16;

    @Autowired
    private SpikeNoteRepository spikeNoteRepository;

    // Generated ids have version 7, carry the current time in their first 48 bits, and never go backwards.
    @Test
    void generatedIdentifiers_whenNotesAreSaved_areVersionSevenAndTimeOrdered() {
        UUID tenantAIdentifier = createTenant("tenant-a");

        List<UUID> generatedIdentifiers = callAsTenant(tenantAIdentifier, this::saveNotesAndCollectIdentifiers);

        long currentMillis = System.currentTimeMillis();
        List<Long> embeddedMillis = generatedIdentifiers.stream()
                .map(noteIdentifier -> noteIdentifier.getMostSignificantBits() >>> TIMESTAMP_SHIFT_BITS)
                .toList();
        assertThat(generatedIdentifiers).allSatisfy(noteIdentifier -> assertThat(noteIdentifier.version()).isEqualTo(7));
        assertThat(embeddedMillis).allSatisfy(millis ->
                assertThat(Math.abs(currentMillis - millis)).isLessThan(ALLOWED_CLOCK_DIFFERENCE_MILLIS));
        assertThat(embeddedMillis).isSorted();
    }

    /** Saves a batch of notes in creation order and returns their generated ids in that order. */
    private List<UUID> saveNotesAndCollectIdentifiers() {
        List<UUID> collectedIdentifiers = new ArrayList<>();
        for (int noteIndex = 0; noteIndex < NOTE_COUNT; noteIndex++) {
            SpikeNoteEntity spikeNoteEntity = new SpikeNoteEntity();
            spikeNoteEntity.setTitle(String.format("uuid probe %d", noteIndex));
            collectedIdentifiers.add(spikeNoteRepository.saveAndFlush(spikeNoteEntity).getId());
        }
        return collectedIdentifiers;
    }
}
