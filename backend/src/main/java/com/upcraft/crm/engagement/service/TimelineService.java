package com.upcraft.crm.engagement.service;

import java.util.Set;
import java.util.UUID;

import org.springframework.modulith.NamedInterface;

import com.upcraft.crm.engagement.dto.response.TimelinePageResponseDTO;

/**
 * The history timeline of a parent record. The caller (a thin controller of the parent's module) has already checked
 * that the signed-in member may read the parent's page.
 */
@NamedInterface("api")
public interface TimelineService {

    /**
     * Reads one page of the timeline, newest first, positioned by an opaque cursor.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param eventTypes the event codes to show, or null or empty for all
     * @param cursor the {@code nextCursor} of the previous page, or null for the first page
     * @param size the page size, or null for the configured default; above the configured maximum it is refused
     * @return the page
     * @throws com.upcraft.crm.common.exception.NotFoundException when the parent does not exist here
     * @throws com.upcraft.crm.common.exception.BadRequestException for an unusable cursor, size or type filter
     */
    TimelinePageResponseDTO readTimeline(String parentType, UUID parentId, Set<String> eventTypes, String cursor,
            Integer size);
}
