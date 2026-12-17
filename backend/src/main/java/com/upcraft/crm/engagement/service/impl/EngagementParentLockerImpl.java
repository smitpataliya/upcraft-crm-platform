package com.upcraft.crm.engagement.service.impl;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.upcraft.crm.common.persistence.TenantAdvisoryLockRepository;
import com.upcraft.crm.engagement.service.EngagementParentLocker;

/**
 * Takes the per-parent write lock with the same name the engine uses (see
 * {@link EngagementParentResolver#parentLockPurpose(String, UUID)}).
 */
@Service
public class EngagementParentLockerImpl implements EngagementParentLocker {

    private final TenantAdvisoryLockRepository tenantAdvisoryLockRepository;

    /**
     * Creates the service.
     *
     * @param tenantAdvisoryLockRepository takes the database lock
     */
    public EngagementParentLockerImpl(TenantAdvisoryLockRepository tenantAdvisoryLockRepository) {
        this.tenantAdvisoryLockRepository = tenantAdvisoryLockRepository;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void lockParent(String parentType, UUID parentId, UUID tenantId) {
        tenantAdvisoryLockRepository.acquireUntilTransactionEnds(
                EngagementParentResolver.parentLockPurpose(parentType, parentId), tenantId);
    }
}
