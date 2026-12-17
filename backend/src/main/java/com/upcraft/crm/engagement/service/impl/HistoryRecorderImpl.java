package com.upcraft.crm.engagement.service.impl;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.upcraft.crm.engagement.entity.HistoryEventEntity;
import com.upcraft.crm.engagement.repository.HistoryEventRepository;
import com.upcraft.crm.engagement.service.HistoryRecorder;

/**
 * Writes history lines inside the transaction of the caller. The time is cut to microseconds, the precision of the
 * database column, so the timeline's cursor compares exactly what is stored.
 */
@Service
public class HistoryRecorderImpl implements HistoryRecorder {

    private final HistoryEventRepository historyEventRepository;
    private final Clock applicationClock;

    /**
     * Creates the recorder.
     *
     * @param historyEventRepository writes history lines
     * @param applicationClock the application clock
     */
    public HistoryRecorderImpl(HistoryEventRepository historyEventRepository, Clock applicationClock) {
        this.historyEventRepository = historyEventRepository;
        this.applicationClock = applicationClock;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void record(String parentType, UUID parentId, String eventType, String summary, UUID referenceId,
            UUID actorUserId) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("A history line must be written inside the change's transaction");
        }
        HistoryEventEntity historyEventEntity = new HistoryEventEntity();
        historyEventEntity.setParentType(parentType);
        historyEventEntity.setParentId(parentId);
        historyEventEntity.setEventType(eventType);
        historyEventEntity.setSummary(summary);
        historyEventEntity.setReferenceId(referenceId);
        historyEventEntity.setActorUserId(actorUserId);
        historyEventEntity.setOccurredAt(applicationClock.instant().truncatedTo(ChronoUnit.MICROS));
        historyEventRepository.saveAndFlush(historyEventEntity);
    }
}
