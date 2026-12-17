package com.upcraft.crm.engagement.controller;

import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.engagement.dto.response.FollowUpResponseDTO;
import com.upcraft.crm.engagement.service.FollowUpQueueService;
import com.upcraft.crm.iam.access.AccessGuard;
import com.upcraft.crm.iam.access.AnyAuthenticated;
import com.upcraft.crm.iam.security.AuthenticatedUser;
import com.upcraft.crm.iam.security.CurrentUserResolver;

/**
 * The "my follow-ups" queue across every kind of record. No single page guards it, so any signed-in member may call it
 * and the service shows only the kinds of record whose page the member may read.
 */
@RestController
@RequestMapping("/api/v1/follow-ups")
@RequiredArgsConstructor
public class FollowUpQueueController {

    private final FollowUpQueueService followUpQueueService;
    private final CurrentUserResolver currentUserResolver;
    private final AccessGuard accessGuard;

    /**
     * Reads one page of the queue.
     *
     * @param bucket overdue, today or upcoming; none for all open follow-ups
     * @param assigneeId whose follow-ups to show; none for the caller's own
     * @param page the zero-based page number
     * @param size the page size
     * @return 200 with the page, soonest first
     */
    @GetMapping
    @AnyAuthenticated
    public ResponseEntity<PageResponseDTO<FollowUpResponseDTO>> readQueue(
            @RequestParam(required = false) String bucket, @RequestParam(required = false) UUID assigneeId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        AuthenticatedUser authenticatedUser = currentUserResolver.requireCurrentUser();
        UUID shownUserId = assigneeId == null ? authenticatedUser.userId() : assigneeId;
        return ResponseEntity.ok(followUpQueueService.readQueue(bucket, shownUserId, accessGuard.readablePages(),
                page, size));
    }
}
