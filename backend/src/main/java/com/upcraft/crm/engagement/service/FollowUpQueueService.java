package com.upcraft.crm.engagement.service;

import java.util.Set;
import java.util.UUID;

import org.springframework.modulith.NamedInterface;

import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.engagement.dto.response.FollowUpResponseDTO;
import com.upcraft.crm.iam.access.PageCode;

/**
 * The "my follow-ups" queue: the open follow-ups of one person across every kind of parent, soonest first. It shows
 * only the kinds of parent whose page the caller may read.
 */
@NamedInterface("api")
public interface FollowUpQueueService {

    /**
     * Reads one page of the queue.
     *
     * @param bucket "overdue", "today" or "upcoming" (any case), or null for all open follow-ups
     * @param assigneeUserId whose follow-ups to show
     * @param readablePages the pages the caller may read
     * @param page the zero-based page number
     * @param size the page size
     * @return the page
     * @throws com.upcraft.crm.common.exception.BadRequestException for a bucket that is not one of the three
     */
    PageResponseDTO<FollowUpResponseDTO> readQueue(String bucket, UUID assigneeUserId, Set<PageCode> readablePages,
            int page, int size);
}
