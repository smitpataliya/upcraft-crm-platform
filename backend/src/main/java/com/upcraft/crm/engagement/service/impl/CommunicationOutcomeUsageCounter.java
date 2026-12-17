package com.upcraft.crm.engagement.service.impl;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.upcraft.crm.engagement.repository.CommunicationLogRepository;
import com.upcraft.crm.engagement.repository.FollowUpRepository;
import com.upcraft.crm.master.service.MasterUsageCounter;

/**
 * Tells the master data engine how many follow-ups and logged conversations use a communication outcome, so an outcome
 * in use cannot be deleted. Both kinds of entry use the same list.
 */
@Component
public class CommunicationOutcomeUsageCounter implements MasterUsageCounter {

    private final FollowUpRepository followUpRepository;
    private final CommunicationLogRepository communicationLogRepository;

    /**
     * Creates the counter.
     *
     * @param followUpRepository counts follow-ups
     * @param communicationLogRepository counts conversations
     */
    public CommunicationOutcomeUsageCounter(FollowUpRepository followUpRepository,
            CommunicationLogRepository communicationLogRepository) {
        this.followUpRepository = followUpRepository;
        this.communicationLogRepository = communicationLogRepository;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String typeCode() {
        return CommunicationLogServiceImpl.OUTCOME_LIST_CODE;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public long countUsage(UUID masterItemId) {
        return followUpRepository.countByOutcomeItemId(masterItemId)
                + communicationLogRepository.countByOutcomeItemId(masterItemId);
    }
}
