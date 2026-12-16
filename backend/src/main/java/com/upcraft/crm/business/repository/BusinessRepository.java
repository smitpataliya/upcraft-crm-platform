package com.upcraft.crm.business.repository;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.upcraft.crm.business.entity.BusinessEntity;

/**
 * Access to the businesses of the current workspace. Hibernate and Row-Level Security limit every query to the
 * tenant bound to the transaction; deleted rows are hidden by the entity.
 */
public interface BusinessRepository extends JpaRepository<BusinessEntity, UUID>,
        JpaSpecificationExecutor<BusinessEntity> {

    /**
     * Finds a business and holds a shared row lock until the transaction ends. Used while a contact is added, so the
     * business cannot be deleted in between; several contacts may be added at the same time.
     *
     * @param businessId the business
     * @return the business, or empty when it does not exist in this workspace
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select businessEntity from BusinessEntity businessEntity where businessEntity.id = :businessId")
    Optional<BusinessEntity> findByIdSharedLock(@Param("businessId") UUID businessId);

    /**
     * Finds a business and holds an exclusive row lock until the transaction ends. Used while a business is deleted,
     * so no contact can be added while its contacts are counted.
     *
     * @param businessId the business
     * @return the business, or empty when it does not exist in this workspace
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select businessEntity from BusinessEntity businessEntity where businessEntity.id = :businessId")
    Optional<BusinessEntity> findByIdExclusiveLock(@Param("businessId") UUID businessId);
}
