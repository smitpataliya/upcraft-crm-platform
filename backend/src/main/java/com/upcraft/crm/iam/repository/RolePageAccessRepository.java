package com.upcraft.crm.iam.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.upcraft.crm.iam.entity.RolePageAccessEntity;

/**
 * Access to the matrix rows of the current business's roles.
 */
public interface RolePageAccessRepository extends JpaRepository<RolePageAccessEntity, UUID> {

    /**
     * Lists the matrix rows of one role (at most one per page, so a small, bounded list).
     *
     * @param roleId the role
     * @return the rows; empty when the role has no access to anything
     */
    List<RolePageAccessEntity> findByRoleId(UUID roleId);
}
