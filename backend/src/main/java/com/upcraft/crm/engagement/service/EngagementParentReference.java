package com.upcraft.crm.engagement.service;

import java.util.UUID;

import org.springframework.modulith.NamedInterface;

import com.upcraft.crm.iam.access.PageCode;

/**
 * A parent record as the engagement engine sees it: enough to know that it exists in the current workspace, which page
 * guards it, and whether it still accepts new activity.
 *
 * @param parentType the kind of parent, for example INQUIRY
 * @param parentId the parent record
 * @param pageCode the page whose access rights guard the parent
 * @param open false when the parent is closed and accepts no new notes, assignments, follow-ups or communications
 */
@NamedInterface("api")
public record EngagementParentReference(String parentType, UUID parentId, PageCode pageCode, boolean open) {
}
