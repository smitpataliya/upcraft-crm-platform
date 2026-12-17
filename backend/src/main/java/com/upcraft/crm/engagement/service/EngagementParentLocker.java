package com.upcraft.crm.engagement.service;

import java.util.UUID;

import org.springframework.modulith.NamedInterface;

/**
 * Lets the module that owns a kind of parent take the same lock the engagement engine takes before it writes for that
 * parent. The owner takes it before it changes whether the parent is open (for example closes an inquiry), so the engine
 * and the owner never write for the same parent at the same moment. Must be called inside a write transaction of the
 * current workspace; the lock is released when that transaction ends.
 */
@NamedInterface("api")
public interface EngagementParentLocker {

    /**
     * Waits for and takes the write lock of one parent until the caller's transaction ends.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param tenantId the workspace
     */
    void lockParent(String parentType, UUID parentId, UUID tenantId);
}
