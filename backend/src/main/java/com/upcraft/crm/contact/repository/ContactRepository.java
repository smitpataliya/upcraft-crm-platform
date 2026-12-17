package com.upcraft.crm.contact.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.upcraft.crm.contact.entity.ContactEntity;

/**
 * Access to the contacts of the current workspace. Hibernate and Row-Level Security limit every query to the
 * tenant bound to the transaction; deleted rows are hidden by the entity.
 */
public interface ContactRepository extends JpaRepository<ContactEntity, UUID>,
        JpaSpecificationExecutor<ContactEntity> {

    /**
     * Counts the contacts of one business, active or not, not deleted.
     *
     * @param businessId the business
     * @return the number of contacts
     */
    long countByBusinessId(UUID businessId);
}
