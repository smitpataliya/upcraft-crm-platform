package com.upcraft.crm.iam.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.upcraft.crm.iam.entity.RoleEntity;

/**
 * Access to the roles of the current business. Hibernate and Row-Level Security limit every query to
 * the business bound to the transaction.
 */
public interface RoleRepository extends JpaRepository<RoleEntity, UUID> {
}
