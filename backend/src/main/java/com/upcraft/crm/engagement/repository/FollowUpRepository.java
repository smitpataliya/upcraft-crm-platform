package com.upcraft.crm.engagement.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.upcraft.crm.engagement.entity.FollowUpEntity;
import com.upcraft.crm.engagement.enums.FollowUpStatus;

/**
 * Access to the follow-ups of the current workspace. Hibernate and Row-Level Security limit every query to the tenant
 * bound to the transaction; deleted rows are hidden by the entity.
 */
public interface FollowUpRepository extends JpaRepository<FollowUpEntity, UUID> {

    /**
     * Reads one page of the follow-ups of a parent.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param pageable the page and sort
     * @return the page
     */
    Page<FollowUpEntity> findByParentTypeAndParentId(String parentType, UUID parentId, Pageable pageable);

    /**
     * Finds a follow-up only when it belongs to the given parent.
     *
     * @param followUpId the follow-up
     * @param parentType the kind of parent
     * @param parentId the parent
     * @return the follow-up, or empty when it does not exist here or belongs to another parent
     */
    Optional<FollowUpEntity> findByIdAndParentTypeAndParentId(UUID followUpId, String parentType, UUID parentId);

    /**
     * Counts the follow-ups of a parent, open or finished.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @return the count
     */
    long countByParentTypeAndParentId(String parentType, UUID parentId);

    /**
     * Counts the follow-ups that use a mode.
     *
     * @param modeItemId the list item
     * @return the count
     */
    long countByModeItemId(UUID modeItemId);

    /**
     * Counts the follow-ups that were completed with an outcome.
     *
     * @param outcomeItemId the list item
     * @return the count
     */
    long countByOutcomeItemId(UUID outcomeItemId);

    /**
     * Reads one page of the queue: the follow-ups of one person in one state whose time lies in a range, limited to the
     * kinds of parent the caller may read.
     *
     * @param assigneeUserId the person the follow-ups belong to
     * @param followUpStatus the state (the queue asks for SCHEDULED)
     * @param parentTypes the kinds of parent the caller may read; must not be empty
     * @param fromInclusive the earliest time
     * @param untilExclusive the first time that is too late
     * @param pageable the page and sort
     * @return the page
     */
    @Query("select followUp from FollowUpEntity followUp where followUp.assigneeUserId = :assigneeUserId "
            + "and followUp.followUpStatus = :followUpStatus and followUp.parentType in :parentTypes "
            + "and followUp.scheduledAt >= :fromInclusive and followUp.scheduledAt < :untilExclusive")
    Page<FollowUpEntity> findQueue(@Param("assigneeUserId") UUID assigneeUserId,
            @Param("followUpStatus") FollowUpStatus followUpStatus,
            @Param("parentTypes") Collection<String> parentTypes, @Param("fromInclusive") Instant fromInclusive,
            @Param("untilExclusive") Instant untilExclusive, Pageable pageable);
}
