package com.upcraft.crm.iam.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.upcraft.crm.iam.access.AccessLevel;
import com.upcraft.crm.iam.access.PageCode;
import com.upcraft.crm.iam.access.RequiresAccess;
import com.upcraft.crm.iam.dto.request.CreateRoleRequestDTO;
import com.upcraft.crm.iam.dto.request.UpdateRoleAccessRequestDTO;
import com.upcraft.crm.iam.dto.request.UpdateRoleRequestDTO;
import com.upcraft.crm.iam.dto.response.RoleDetailResponseDTO;
import com.upcraft.crm.iam.dto.response.RoleSummaryResponseDTO;
import com.upcraft.crm.iam.security.AuthenticatedUser;
import com.upcraft.crm.iam.security.CurrentUserResolver;
import com.upcraft.crm.iam.service.RoleService;

/**
 * HTTP entry point for roles and their page-access matrices. Every endpoint needs the admin-only page
 * ROLES_AND_ACCESS, so in practice only the Admin role can call it (ADR-0012). Only translates between HTTP and
 * {@link RoleService}.
 */
@RestController
@RequestMapping("/api/v1/roles")
@RequiredArgsConstructor
@Tag(name = "Roles and access")
public class RoleController {

    private final RoleService roleService;
    private final CurrentUserResolver currentUserResolver;

    /**
     * Lists the roles of the business.
     *
     * @return 200 with the roles and their member counts
     */
    @GetMapping
    @RequiresAccess(page = PageCode.ROLES_AND_ACCESS, level = AccessLevel.READ)
    @Operation(summary = "List the roles of the business")
    public ResponseEntity<List<RoleSummaryResponseDTO>> listRoles() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(roleService.listRoles());
    }

    /**
     * Returns one role with its whole matrix.
     *
     * @param roleId the role
     * @return 200 with the role; 404 when it does not exist in this business
     */
    @GetMapping("/{roleId}")
    @RequiresAccess(page = PageCode.ROLES_AND_ACCESS, level = AccessLevel.READ)
    @Operation(summary = "Get one role with its matrix")
    public ResponseEntity<RoleDetailResponseDTO> getRole(@PathVariable UUID roleId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(roleService.getRole(roleId));
    }

    /**
     * Creates a role with an empty matrix.
     *
     * @param createRoleRequestDTO the name and description
     * @return 201 with the new role; 409 when the name is taken or the role limit is reached
     */
    @PostMapping
    @RequiresAccess(page = PageCode.ROLES_AND_ACCESS, level = AccessLevel.WRITE)
    @Operation(summary = "Create a role")
    public ResponseEntity<RoleDetailResponseDTO> createRole(
            @Valid @RequestBody CreateRoleRequestDTO createRoleRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        RoleDetailResponseDTO createdRole = roleService.createRole(createRoleRequestDTO, actor.userId(),
                actor.tenantId());
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(createdRole);
    }

    /**
     * Creates a role that starts with a copy of another role's matrix.
     *
     * @param roleId the role to copy
     * @param createRoleRequestDTO the new role's name and description
     * @return 201 with the new role; 404 when the source does not exist; 409 when the name is taken
     */
    @PostMapping("/{roleId}/clone")
    @RequiresAccess(page = PageCode.ROLES_AND_ACCESS, level = AccessLevel.WRITE)
    @Operation(summary = "Clone a role with its matrix")
    public ResponseEntity<RoleDetailResponseDTO> cloneRole(@PathVariable UUID roleId,
            @Valid @RequestBody CreateRoleRequestDTO createRoleRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        RoleDetailResponseDTO clonedRole = roleService.cloneRole(roleId, createRoleRequestDTO, actor.userId(),
                actor.tenantId());
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(clonedRole);
    }

    /**
     * Renames a role or changes its description.
     *
     * @param roleId the role
     * @param updateRoleRequestDTO the new values and the version the editor loaded
     * @return 200 with the changed role; 409 for the Admin role, a taken name or an outdated version
     */
    @PatchMapping("/{roleId}")
    @RequiresAccess(page = PageCode.ROLES_AND_ACCESS, level = AccessLevel.WRITE)
    @Operation(summary = "Rename a role or change its description")
    public ResponseEntity<RoleDetailResponseDTO> updateRole(@PathVariable UUID roleId,
            @Valid @RequestBody UpdateRoleRequestDTO updateRoleRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        RoleDetailResponseDTO updatedRole = roleService.updateRole(roleId, updateRoleRequestDTO, actor.userId(),
                actor.tenantId());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(updatedRole);
    }

    /**
     * Replaces the whole matrix of a role.
     *
     * @param roleId the role
     * @param updateRoleAccessRequestDTO the rows and the version the editor loaded
     * @return 200 with the role and its new matrix; 400 for an invalid matrix; 409 for the Admin role or an
     *         outdated version
     */
    @PutMapping("/{roleId}/access")
    @RequiresAccess(page = PageCode.ROLES_AND_ACCESS, level = AccessLevel.WRITE)
    @Operation(summary = "Replace the page-access matrix of a role")
    public ResponseEntity<RoleDetailResponseDTO> updateRoleAccess(@PathVariable UUID roleId,
            @Valid @RequestBody UpdateRoleAccessRequestDTO updateRoleAccessRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        RoleDetailResponseDTO updatedRole = roleService.updateRoleAccess(roleId, updateRoleAccessRequestDTO,
                actor.userId(), actor.tenantId());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(updatedRole);
    }

    /**
     * Deletes a role nobody holds.
     *
     * @param roleId the role
     * @return 204; 409 for the Admin role or a role that is still in use
     */
    @DeleteMapping("/{roleId}")
    @RequiresAccess(page = PageCode.ROLES_AND_ACCESS, level = AccessLevel.WRITE)
    @Operation(summary = "Delete an unused role")
    public ResponseEntity<Void> deleteRole(@PathVariable UUID roleId) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        roleService.deleteRole(roleId, actor.userId(), actor.tenantId());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
