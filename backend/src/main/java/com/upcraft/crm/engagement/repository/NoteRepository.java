package com.upcraft.crm.engagement.repository;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.upcraft.crm.engagement.entity.NoteEntity;

/**
 * Access to the notes of the current workspace. Hibernate and Row-Level Security limit every query to the tenant bound
 * to the transaction; deleted rows are hidden by the entity.
 */
public interface NoteRepository extends JpaRepository<NoteEntity, UUID> {

    /**
     * Reads one page of the notes of a parent.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param pageable the page and sort
     * @return the page
     */
    Page<NoteEntity> findByParentTypeAndParentId(String parentType, UUID parentId, Pageable pageable);

    /**
     * Counts the notes of a parent.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @return the count
     */
    long countByParentTypeAndParentId(String parentType, UUID parentId);
}
