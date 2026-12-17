package com.upcraft.crm.engagement.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.upcraft.crm.engagement.entity.CommunicationLogEntity;

/**
 * Access to the logged conversations of the current workspace. Hibernate and Row-Level Security limit every query to
 * the tenant bound to the transaction; deleted rows are hidden by the entity.
 */
public interface CommunicationLogRepository extends JpaRepository<CommunicationLogEntity, UUID> {

    /**
     * Reads one page of the conversations of a parent.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param pageable the page and sort
     * @return the page
     */
    Page<CommunicationLogEntity> findByParentTypeAndParentId(String parentType, UUID parentId, Pageable pageable);

    /**
     * Finds a conversation only when it belongs to the given parent.
     *
     * @param communicationLogId the conversation
     * @param parentType the kind of parent
     * @param parentId the parent
     * @return the conversation, or empty when it does not exist here or belongs to another parent
     */
    Optional<CommunicationLogEntity> findByIdAndParentTypeAndParentId(UUID communicationLogId, String parentType,
            UUID parentId);

    /**
     * Counts the conversations of a parent.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @return the count
     */
    long countByParentTypeAndParentId(String parentType, UUID parentId);

    /**
     * Counts the conversations that use a type.
     *
     * @param typeItemId the list item
     * @return the count
     */
    long countByTypeItemId(UUID typeItemId);

    /**
     * Counts the conversations that ended with an outcome.
     *
     * @param outcomeItemId the list item
     * @return the count
     */
    long countByOutcomeItemId(UUID outcomeItemId);
}
