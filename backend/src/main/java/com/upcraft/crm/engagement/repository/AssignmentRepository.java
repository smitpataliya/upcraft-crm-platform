package com.upcraft.crm.engagement.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.upcraft.crm.engagement.entity.AssignmentEntity;

/**
 * Access to the responsible persons of the current workspace. Hibernate and Row-Level Security limit every query to the
 * tenant bound to the transaction; removed assignments are hidden by the entity.
 */
public interface AssignmentRepository extends JpaRepository<AssignmentEntity, UUID> {

    /**
     * Lists the responsible persons of a parent, oldest first.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @return the assignments
     */
    List<AssignmentEntity> findByParentTypeAndParentIdOrderByCreatedAtAscIdAsc(String parentType, UUID parentId);

    /**
     * Finds an assignment by its id, only when it belongs to the given parent (an id of another parent is "not
     * found").
     *
     * @param assignmentId the assignment
     * @param parentType the kind of parent
     * @param parentId the parent
     * @return the assignment, or empty
     */
    Optional<AssignmentEntity> findByIdAndParentTypeAndParentId(UUID assignmentId, String parentType, UUID parentId);

    /**
     * Tells whether a person is already assigned to a parent.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param assigneeUserId the person
     * @return true when a live assignment exists
     */
    boolean existsByParentTypeAndParentIdAndAssigneeUserId(String parentType, UUID parentId, UUID assigneeUserId);

    /**
     * Counts the responsible persons of a parent.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @return the count
     */
    long countByParentTypeAndParentId(String parentType, UUID parentId);
}
