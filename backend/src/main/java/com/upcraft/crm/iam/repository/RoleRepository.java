package com.upcraft.crm.iam.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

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

    /**
     * Locks the business's system Admin role row until the transaction ends. Every change that can reduce the number
     * of active Admins takes this lock first, so two such changes arriving together are handled one after the other
     * (the last-admin guard, ADR-0013). The database trigger takes the same lock.
     *
     * @return the system role of the current business, or empty when it has none
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select role from RoleEntity role where role.systemRole = true")
    Optional<RoleEntity> lockSystemRole();
}
