package com.upcraft.crm.engagement.service;

import java.util.Optional;
import java.util.UUID;

import org.springframework.modulith.NamedInterface;

import com.upcraft.crm.iam.access.PageCode;

/**
 * Implemented once per kind of parent by the module that owns it (the inquiry module for INQUIRY), so the engagement
 * engine can check a parent without depending on that module (ADR-0017). The engine collects every implementation by
 * injection and refuses to start when two claim the same kind.
 */
@NamedInterface("api")
public interface EngagementParentLookup {

    /**
     * Names the kind of parent this lookup answers for.
     *
     * @return the parent type, capital letters, digits and underscores, for example INQUIRY
     */
    String parentType();

    /**
     * Names the page whose access rights guard this kind of parent, for example INQUIRIES.
     *
     * @return the page
     */
    PageCode pageCode();

    /**
     * Finds a parent in the current workspace. Called inside a transaction bound to the workspace, so a parent of
     * another workspace is never found.
     *
     * @param parentId the parent record
     * @return the parent, or empty when it does not exist here or is deleted
     */
    Optional<EngagementParentReference> findParent(UUID parentId);
}
