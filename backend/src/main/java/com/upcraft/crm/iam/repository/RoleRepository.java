package com.upcraft.crm.iam.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.upcraft.crm.iam.entity.RoleEntity;

/**
 * Access to the roles of the current business. Hibernate and Row-Level Security limit every query to
 * the business bound to the transaction.
 */
public interface RoleRepository extends JpaRepository<RoleEntity, UUID> {

    /**
     * Lists every role of the current business (not deleted), by name. Bounded by the configured
     * maximum number of roles per business.
     *
     * @return the roles in name order
     */
    List<RoleEntity> findAllByOrderByNameAsc();

    /**
     * Tells whether a role of the current business already has this name, ignoring letter case.
     *
     * @param name the name to look for
     * @return true when the name is taken by a role that is not deleted
     */
    boolean existsByNameIgnoreCase(String name);
}
