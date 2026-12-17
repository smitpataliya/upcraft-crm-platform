package com.upcraft.crm.engagement.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.upcraft.crm.engagement.entity.CommunicationLogContactEntity;

/**
 * Access to the contacts of logged conversations in the current workspace. Hibernate and Row-Level Security limit every
 * query to the tenant bound to the transaction; removed links are hidden by the entity.
 */
public interface CommunicationLogContactRepository extends JpaRepository<CommunicationLogContactEntity, UUID> {

    /**
     * Reads the contact links of several conversations in one query.
     *
     * @param communicationLogIds the conversations
     * @return the links
     */
    List<CommunicationLogContactEntity> findByCommunicationLogIdIn(Collection<UUID> communicationLogIds);

    /**
     * Reads the contact links of one conversation.
     *
     * @param communicationLogId the conversation
     * @return the links
     */
    List<CommunicationLogContactEntity> findByCommunicationLogId(UUID communicationLogId);
}
