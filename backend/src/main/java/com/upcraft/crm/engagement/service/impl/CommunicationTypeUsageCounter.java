package com.upcraft.crm.engagement.service.impl;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.upcraft.crm.engagement.repository.CommunicationLogRepository;
import com.upcraft.crm.master.service.MasterUsageCounter;

/**
 * Tells the master data engine how many logged conversations use a communication type, so a type in use cannot be
 * deleted.
 */
@Component
public class CommunicationTypeUsageCounter implements MasterUsageCounter {

    private final CommunicationLogRepository communicationLogRepository;

    /**
     * Creates the counter.
     *
     * @param communicationLogRepository counts conversations
     */
    public CommunicationTypeUsageCounter(CommunicationLogRepository communicationLogRepository) {
        this.communicationLogRepository = communicationLogRepository;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String typeCode() {
        return CommunicationLogServiceImpl.TYPE_LIST_CODE;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public long countUsage(UUID masterItemId) {
        return communicationLogRepository.countByTypeItemId(masterItemId);
    }
}
