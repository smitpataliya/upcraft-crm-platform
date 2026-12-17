package com.upcraft.crm.engagement.service.impl;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.upcraft.crm.engagement.repository.FollowUpRepository;
import com.upcraft.crm.master.service.MasterUsageCounter;

/**
 * Tells the master data engine how many follow-ups use a follow-up mode, so a mode in use cannot be deleted.
 */
@Component
public class FollowUpModeUsageCounter implements MasterUsageCounter {

    private final FollowUpRepository followUpRepository;

    /**
     * Creates the counter.
     *
     * @param followUpRepository counts follow-ups
     */
    public FollowUpModeUsageCounter(FollowUpRepository followUpRepository) {
        this.followUpRepository = followUpRepository;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String typeCode() {
        return FollowUpServiceImpl.MODE_LIST_CODE;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public long countUsage(UUID masterItemId) {
        return followUpRepository.countByModeItemId(masterItemId);
    }
}
