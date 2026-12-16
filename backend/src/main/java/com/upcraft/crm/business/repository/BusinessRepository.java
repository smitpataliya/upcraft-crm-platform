package com.upcraft.crm.business.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.upcraft.crm.business.entity.BusinessEntity;

/**
 * Access to the businesses of the current workspace. Hibernate and Row-Level Security limit every query to the
 * tenant bound to the transaction; deleted rows are hidden by the entity.
 */
public interface BusinessRepository extends JpaRepository<BusinessEntity, UUID>,
        JpaSpecificationExecutor<BusinessEntity> {
}
