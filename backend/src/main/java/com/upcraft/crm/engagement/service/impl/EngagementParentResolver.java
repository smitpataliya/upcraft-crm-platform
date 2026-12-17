package com.upcraft.crm.engagement.service.impl;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.common.exception.NotFoundException;
import com.upcraft.crm.common.persistence.TenantAdvisoryLockRepository;
import com.upcraft.crm.engagement.service.EngagementParentLookup;
import com.upcraft.crm.engagement.service.EngagementParentReference;
import com.upcraft.crm.iam.access.PageCode;

/**
 * The only code that checks a parent before the engine reads or writes for it (ADR-0017 decision 1). It asks the
 * lookup that the parent's module registered; a parent that does not exist in the current workspace, is deleted, or has
 * no registered kind is "not found", so an id of another workspace cannot be used. A write also takes a lock for the
 * parent, so the limit checks of its notes and assignees cannot be passed by two requests at once.
 */
@Component
public class EngagementParentResolver {

    private static final String PARENT_LOCK_PURPOSE_PREFIX = "crm.engagement.parent.";

    /**
     * Names the lock that makes the writes of one parent take turns. The parent's own module takes the same lock when it
     * changes whether the parent is open, so a note cannot be added while the parent is being closed.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @return the lock name
     */
    static String parentLockPurpose(String parentType, UUID parentId) {
        return PARENT_LOCK_PURPOSE_PREFIX + parentType + "." + parentId;
    }

    private final Map<String, EngagementParentLookup> lookupsByParentType = new HashMap<>();
    private final TenantAdvisoryLockRepository tenantAdvisoryLockRepository;

    /**
     * Creates the resolver and refuses to start when two lookups claim the same kind of parent.
     *
     * @param engagementParentLookups the lookups of every module that owns a kind of parent (none until one exists)
     * @param tenantAdvisoryLockRepository makes the writes of one parent take turns
     */
    public EngagementParentResolver(List<EngagementParentLookup> engagementParentLookups,
            TenantAdvisoryLockRepository tenantAdvisoryLockRepository) {
        this.tenantAdvisoryLockRepository = tenantAdvisoryLockRepository;
        for (EngagementParentLookup engagementParentLookup : engagementParentLookups) {
            EngagementParentLookup earlierLookup = lookupsByParentType.put(engagementParentLookup.parentType(),
                    engagementParentLookup);
            if (earlierLookup != null) {
                throw new IllegalStateException("Two parent lookups for the parent type "
                        + engagementParentLookup.parentType());
            }
        }
    }

    /**
     * Finds a parent for a read. A closed parent is returned, because its history and notes stay readable.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @return the parent
     * @throws NotFoundException when the kind is unknown or the parent does not exist in this workspace
     */
    public EngagementParentReference requireParent(String parentType, UUID parentId) {
        EngagementParentLookup engagementParentLookup = lookupsByParentType.get(parentType);
        if (engagementParentLookup == null) {
            throw new NotFoundException(ErrorCode.RESOURCE_NOT_FOUND, "No parent lookup. parentType=" + parentType);
        }
        return engagementParentLookup.findParent(parentId).orElseThrow(() -> new NotFoundException(
                ErrorCode.RESOURCE_NOT_FOUND, "No such parent. parentType=" + parentType + ", parentId=" + parentId));
    }

    /**
     * Lists the kinds of parent that are guarded by any of the given pages, for a list that spans every kind (the
     * follow-up queue shows only the kinds the caller may read).
     *
     * @param pageCodes the pages the caller may read
     * @return the kinds of parent on those pages; none when no lookup is registered for them
     */
    public Set<String> findParentTypesOnPages(Set<PageCode> pageCodes) {
        return lookupsByParentType.values().stream()
                .filter(engagementParentLookup -> pageCodes.contains(engagementParentLookup.pageCode()))
                .map(EngagementParentLookup::parentType)
                .collect(Collectors.toSet());
    }

    /**
     * Finds a parent for a write: takes the parent's lock first, then checks that the parent exists and still accepts
     * new activity. Must run inside a write transaction.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param tenantId the workspace
     * @return the parent
     * @throws NotFoundException when the kind is unknown or the parent does not exist in this workspace
     * @throws ConflictException when the parent is closed
     */
    public EngagementParentReference requireOpenParentForWrite(String parentType, UUID parentId, UUID tenantId) {
        tenantAdvisoryLockRepository.acquireUntilTransactionEnds(parentLockPurpose(parentType, parentId), tenantId);
        EngagementParentReference engagementParentReference = requireParent(parentType, parentId);
        if (!engagementParentReference.open()) {
            throw new ConflictException(ErrorCode.ENGAGEMENT_PARENT_CLOSED,
                    "Parent is closed. parentType=" + parentType + ", parentId=" + parentId);
        }
        return engagementParentReference;
    }
}
