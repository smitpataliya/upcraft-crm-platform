package com.upcraft.crm.engagement.service;

import java.util.List;
import java.util.UUID;

import org.springframework.modulith.NamedInterface;

import com.upcraft.crm.engagement.dto.request.CreateAssignmentRequestDTO;
import com.upcraft.crm.engagement.dto.response.AssignmentResponseDTO;

/**
 * Responsible persons of a parent record. The caller (a thin controller of the parent's module) has already checked that
 * the signed-in member may use the parent's page; this service checks the parent and the person.
 */
@NamedInterface("api")
public interface AssignmentService {

    /**
     * Makes a person responsible for a parent and writes the history line in the same transaction.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param createAssignmentRequestDTO the person
     * @param actorUserId who makes the assignment
     * @param tenantId the workspace
     * @return the assignment
     * @throws com.upcraft.crm.common.exception.NotFoundException when the parent does not exist here
     * @throws com.upcraft.crm.common.exception.BadRequestException when the person is not an active member here
     * @throws com.upcraft.crm.common.exception.ConflictException when the parent is closed, the person is already
     *         assigned, or the parent has too many assignees
     */
    AssignmentResponseDTO assign(String parentType, UUID parentId,
            CreateAssignmentRequestDTO createAssignmentRequestDTO, UUID actorUserId, UUID tenantId);

    /**
     * Removes a responsible person from a parent (a soft delete) and writes the history line in the same transaction.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param assignmentId the assignment; one that belongs to another parent is "not found"
     * @param actorUserId who removes it
     * @param tenantId the workspace
     * @throws com.upcraft.crm.common.exception.NotFoundException when the parent or the assignment does not exist here
     * @throws com.upcraft.crm.common.exception.ConflictException when the parent is closed
     */
    void unassign(String parentType, UUID parentId, UUID assignmentId, UUID actorUserId, UUID tenantId);

    /**
     * Lists the responsible persons of a parent, oldest first. Bounded by the configured maximum per parent.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @return the assignments
     * @throws com.upcraft.crm.common.exception.NotFoundException when the parent does not exist here
     */
    List<AssignmentResponseDTO> listAssignments(String parentType, UUID parentId);
}
