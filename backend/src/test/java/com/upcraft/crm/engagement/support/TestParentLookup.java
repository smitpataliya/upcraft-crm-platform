package com.upcraft.crm.engagement.support;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import com.upcraft.crm.engagement.service.EngagementParentLookup;
import com.upcraft.crm.engagement.service.EngagementParentReference;
import com.upcraft.crm.iam.access.PageCode;
import com.upcraft.crm.platform.tenancy.TenantContextHolder;

/**
 * TEST ONLY (lives in src/test, never packaged). Stands in for the parent module that does not exist yet: it knows the
 * parents a test registered and, like the real lookups will, finds a parent only for the workspace bound to the current
 * transaction. The guarding page is Contacts, so access tests can give a role Read or Write on it. Remove it when the
 * inquiry module registers the first real lookup, if the engagement tests no longer need a second parent type.
 */
@Component
public class TestParentLookup implements EngagementParentLookup {

    /** The parent type the engagement tests use. */
    public static final String TEST_PARENT_TYPE = "TEST_PARENT";

    private final Map<UUID, UUID> workspaceByParentId = new ConcurrentHashMap<>();
    private final Set<UUID> closedParentIds = ConcurrentHashMap.newKeySet();

    /**
     * Registers a parent in a workspace.
     *
     * @param tenantId the workspace the parent belongs to
     * @return the new parent id
     */
    public UUID registerParent(UUID tenantId) {
        UUID parentId = UUID.randomUUID();
        workspaceByParentId.put(parentId, tenantId);
        return parentId;
    }

    /**
     * Closes a parent: it stays readable and accepts no new activity.
     *
     * @param parentId the parent
     */
    public void closeParent(UUID parentId) {
        closedParentIds.add(parentId);
    }

    /**
     * Deletes a parent, as a soft delete would: the lookup no longer finds it.
     *
     * @param parentId the parent
     */
    public void deleteParent(UUID parentId) {
        workspaceByParentId.remove(parentId);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public String parentType() {
        return TEST_PARENT_TYPE;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public PageCode pageCode() {
        return PageCode.CONTACTS;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<EngagementParentReference> findParent(UUID parentId) {
        Optional<UUID> currentTenantId = TenantContextHolder.findCurrentTenantIdentifier();
        boolean isVisible = currentTenantId.isPresent()
                && currentTenantId.get().equals(workspaceByParentId.get(parentId));
        return isVisible
                ? Optional.of(new EngagementParentReference(TEST_PARENT_TYPE, parentId, PageCode.CONTACTS,
                        !closedParentIds.contains(parentId)))
                : Optional.empty();
    }
}
