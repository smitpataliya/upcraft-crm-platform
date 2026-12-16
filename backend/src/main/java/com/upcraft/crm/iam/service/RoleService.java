package com.upcraft.crm.iam.service;

import java.util.List;
import java.util.UUID;

import com.upcraft.crm.iam.dto.request.CreateRoleRequestDTO;
import com.upcraft.crm.iam.dto.request.UpdateRoleAccessRequestDTO;
import com.upcraft.crm.iam.dto.request.UpdateRoleRequestDTO;
import com.upcraft.crm.iam.dto.response.RoleDetailResponseDTO;
import com.upcraft.crm.iam.dto.response.RoleSummaryResponseDTO;

/**
 * Manages the roles of the business the request is bound to and their page-access matrices (doc 10, ADR-0012).
 * Only the Admin role may call it (the controller requires the admin-only Roles and access page). The Admin role
 * itself can be listed, read and cloned but never changed or deleted. Every change is written to the audit log in
 * the same transaction and makes the business's cached page rights stale on this server at once.
 */
public interface RoleService {

    /**
     * Lists the roles of the business with their member counts.
     *
     * @return the roles by name; at most the configured maximum
     */
    List<RoleSummaryResponseDTO> listRoles();

    /**
     * Returns one role with its whole matrix.
     *
     * @param roleId the role
     * @return the role and one matrix row per page
     * @throws com.upcraft.crm.common.exception.NotFoundException when no such role exists in this business
     */
    RoleDetailResponseDTO getRole(UUID roleId);

    /**
     * Creates a role with an empty matrix (no access to anything).
     *
     * @param createRoleRequestDTO the name and description
     * @param actorUserId the Admin making the change
     * @param tenantId the business
     * @return the new role
     * @throws com.upcraft.crm.common.exception.ConflictException when the name is taken or the business already
     *         has the maximum number of roles
     */
    RoleDetailResponseDTO createRole(CreateRoleRequestDTO createRoleRequestDTO, UUID actorUserId, UUID tenantId);

    /**
     * Creates a role that starts with a copy of another role's matrix. Cloning the Admin role gives a role with
     * every page that can be granted (the admin-only pages are left out).
     *
     * @param sourceRoleId the role to copy
     * @param createRoleRequestDTO the new role's name and description
     * @param actorUserId the Admin making the change
     * @param tenantId the business
     * @return the new role
     * @throws com.upcraft.crm.common.exception.NotFoundException when the source role does not exist here
     * @throws com.upcraft.crm.common.exception.ConflictException when the name is taken or the limit is reached
     */
    RoleDetailResponseDTO cloneRole(UUID sourceRoleId, CreateRoleRequestDTO createRoleRequestDTO, UUID actorUserId,
            UUID tenantId);

    /**
     * Renames a role or changes its description.
     *
     * @param roleId the role
     * @param updateRoleRequestDTO the new values and the version the editor loaded
     * @param actorUserId the Admin making the change
     * @param tenantId the business
     * @return the changed role
     * @throws com.upcraft.crm.common.exception.ConflictException for the Admin role, a taken name, or a version
     *         that is no longer current
     */
    RoleDetailResponseDTO updateRole(UUID roleId, UpdateRoleRequestDTO updateRoleRequestDTO, UUID actorUserId,
            UUID tenantId);

    /**
     * Replaces the whole matrix of a role.
     *
     * @param roleId the role
     * @param updateRoleAccessRequestDTO the rows and the version the editor loaded
     * @param actorUserId the Admin making the change
     * @param tenantId the business
     * @return the role with its new matrix
     * @throws com.upcraft.crm.common.exception.BadRequestException for an unknown page, a duplicate page, write
     *         without read, or an admin-only page
     * @throws com.upcraft.crm.common.exception.ConflictException for the Admin role or an outdated version
     */
    RoleDetailResponseDTO updateRoleAccess(UUID roleId, UpdateRoleAccessRequestDTO updateRoleAccessRequestDTO,
            UUID actorUserId, UUID tenantId);

    /**
     * Deletes a role that no user holds (soft delete; the name becomes free again).
     *
     * @param roleId the role
     * @param actorUserId the Admin making the change
     * @param tenantId the business
     * @throws com.upcraft.crm.common.exception.ConflictException for the Admin role, or when any membership
     *         (invited, active or disabled) still holds the role
     */
    void deleteRole(UUID roleId, UUID actorUserId, UUID tenantId);
}
