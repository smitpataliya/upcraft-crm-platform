package com.upcraft.crm.engagement.service;

import java.util.UUID;

import org.springframework.modulith.NamedInterface;

/**
 * Writes lines of the history timeline. It is called by the service that makes the change, inside that service's
 * write transaction, so a change and its history line cannot separate (ADR-0017 decision 3).
 */
@NamedInterface("api")
public interface HistoryRecorder {

    /**
     * Adds one line to the history of a parent. Fails when no transaction is running, because a history line written
     * outside the change's transaction could survive a rolled-back change.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param eventType the event code, capital letters, digits and underscores
     * @param summary a fixed short text; never personal data or free text typed by a user
     * @param referenceId the record or person the event is about, or null
     * @param actorUserId who did it, or null for the system
     */
    void record(String parentType, UUID parentId, String eventType, String summary, UUID referenceId,
            UUID actorUserId);
}
