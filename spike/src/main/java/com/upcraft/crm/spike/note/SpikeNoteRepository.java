package com.upcraft.crm.spike.note;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Data access for spike notes. The native query exists on purpose: Hibernate's tenant predicate
 * does not apply to native SQL, so tests use it to prove Row-Level Security alone stops a leak.
 */
public interface SpikeNoteRepository extends JpaRepository<SpikeNoteEntity, UUID> {

    /**
     * Reads every row with plain SQL and no tenant filter in the statement (the "forgotten filter" case).
     *
     * @return all notes the database policy lets the current transaction see
     */
    @Query(value = "select * from spike_note", nativeQuery = true)
    List<SpikeNoteEntity> findAllWithNativeQueryAndNoTenantFilter();

    /**
     * Renames one note by id through JPQL.
     *
     * @param noteIdentifier id of the note to rename
     * @param newTitle the new title
     * @return number of rows changed
     */
    @Modifying
    @Query("update SpikeNoteEntity spikeNote set spikeNote.title = :newTitle where spikeNote.id = :noteIdentifier")
    int updateTitleByIdentifier(@Param("noteIdentifier") UUID noteIdentifier, @Param("newTitle") String newTitle);

    /**
     * Deletes one note by id through JPQL.
     *
     * @param noteIdentifier id of the note to delete
     * @return number of rows deleted
     */
    @Modifying
    @Query("delete from SpikeNoteEntity spikeNote where spikeNote.id = :noteIdentifier")
    int deleteByIdentifier(@Param("noteIdentifier") UUID noteIdentifier);
}
