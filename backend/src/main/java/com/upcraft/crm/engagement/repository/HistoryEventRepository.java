package com.upcraft.crm.engagement.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.upcraft.crm.engagement.entity.HistoryEventEntity;

/**
 * Access to the history of the current workspace. Hibernate and Row-Level Security limit every query to the tenant
 * bound to the transaction. The timeline is read through a specification (parent, optional event types, keyset
 * position), so there is no query method per combination.
 */
public interface HistoryEventRepository
        extends JpaRepository<HistoryEventEntity, UUID>, JpaSpecificationExecutor<HistoryEventEntity> {
}
