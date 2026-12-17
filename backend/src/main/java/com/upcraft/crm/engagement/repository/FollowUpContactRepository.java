package com.upcraft.crm.engagement.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.upcraft.crm.engagement.entity.FollowUpContactEntity;

/**
 * Access to the contacts of follow-ups in the current workspace. Hibernate and Row-Level Security limit every query to
 * the tenant bound to the transaction; removed links are hidden by the entity.
 */
public interface FollowUpContactRepository extends JpaRepository<FollowUpContactEntity, UUID> {

    /**
     * Reads the contact links of several follow-ups in one query.
     *
     * @param followUpIds the follow-ups
     * @return the links
     */
    List<FollowUpContactEntity> findByFollowUpIdIn(Collection<UUID> followUpIds);

    /**
     * Reads the contact links of one follow-up.
     *
     * @param followUpId the follow-up
     * @return the links
     */
    List<FollowUpContactEntity> findByFollowUpId(UUID followUpId);
}
