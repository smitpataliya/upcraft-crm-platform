package com.upcraft.crm.engagement.service.impl;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.BadRequestException;
import com.upcraft.crm.common.util.ListQuerySupport;
import com.upcraft.crm.engagement.config.CrmEngagementProperties;
import com.upcraft.crm.engagement.dto.response.FollowUpResponseDTO;
import com.upcraft.crm.engagement.entity.FollowUpEntity;
import com.upcraft.crm.engagement.enums.FollowUpBucket;
import com.upcraft.crm.engagement.enums.FollowUpStatus;
import com.upcraft.crm.engagement.repository.FollowUpRepository;
import com.upcraft.crm.engagement.service.FollowUpQueueService;
import com.upcraft.crm.iam.access.PageCode;

/**
 * The "my follow-ups" queue. It reads only open (SCHEDULED) follow-ups of one person, only of the kinds of parent the
 * caller may read, and cuts them into overdue, today and upcoming by the clock and the configured time zone. The page
 * is ordered by date, soonest first, with the id as tie-breaker so the pages are stable.
 */
@Service
public class FollowUpQueueServiceImpl implements FollowUpQueueService {

    private static final String SORT_SCHEDULED_AT = "scheduledAt";
    private static final Instant EARLIEST = Instant.EPOCH;
    private static final Instant LATEST = Instant.parse("9999-12-31T00:00:00Z");

    private final FollowUpRepository followUpRepository;
    private final EngagementParentResolver engagementParentResolver;
    private final EngagementResponseAssembler engagementResponseAssembler;
    private final CrmEngagementProperties crmEngagementProperties;
    private final Clock applicationClock;
    private final TransactionTemplate readOnlyTransactionTemplate;

    /**
     * Creates the service.
     *
     * @param followUpRepository reads the queue
     * @param engagementParentResolver tells which kinds of parent sit on which page
     * @param engagementResponseAssembler builds response DTOs
     * @param crmEngagementProperties holds the time zone of "today"
     * @param applicationClock the application clock
     * @param platformTransactionManager the tenant-aware transaction manager
     */
    public FollowUpQueueServiceImpl(FollowUpRepository followUpRepository,
            EngagementParentResolver engagementParentResolver, EngagementResponseAssembler engagementResponseAssembler,
            CrmEngagementProperties crmEngagementProperties, Clock applicationClock,
            PlatformTransactionManager platformTransactionManager) {
        this.followUpRepository = followUpRepository;
        this.engagementParentResolver = engagementParentResolver;
        this.engagementResponseAssembler = engagementResponseAssembler;
        this.crmEngagementProperties = crmEngagementProperties;
        this.applicationClock = applicationClock;
        this.readOnlyTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.readOnlyTransactionTemplate.setReadOnly(true);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public PageResponseDTO<FollowUpResponseDTO> readQueue(String bucket, UUID assigneeUserId,
            Set<PageCode> readablePages, int page, int size) {
        FollowUpBucket followUpBucket = parseBucket(bucket);
        Pageable pageable = buildPageable(page, size);
        Set<String> parentTypes = engagementParentResolver.findParentTypesOnPages(readablePages);
        if (parentTypes.isEmpty()) {
            return PageResponseDTO.of(Page.empty(pageable), List.<FollowUpResponseDTO>of());
        }
        Instant now = applicationClock.instant();
        ZoneId queueZone = ZoneId.of(crmEngagementProperties.queueZone());
        Instant endOfToday = now.atZone(queueZone).toLocalDate().plusDays(1).atStartOfDay(queueZone).toInstant();
        Instant from = lowerBound(followUpBucket, now, endOfToday);
        Instant until = upperBound(followUpBucket, now, endOfToday);
        return readOnlyTransactionTemplate.execute(transactionStatus -> {
            Page<FollowUpEntity> foundPage = followUpRepository.findQueue(assigneeUserId, FollowUpStatus.SCHEDULED,
                    parentTypes, from, until, pageable);
            return PageResponseDTO.of(foundPage,
                    engagementResponseAssembler.toFollowUpResponses(foundPage.getContent()));
        });
    }

    /**
     * Reads the bucket word; no word means every open follow-up, an unknown word is refused.
     */
    private FollowUpBucket parseBucket(String bucket) {
        if (bucket == null || bucket.isBlank()) {
            return null;
        }
        // The text is not put in the message: it comes from the query string and the message is logged.
        return FollowUpBucket.findByCode(bucket).orElseThrow(() -> new BadRequestException(
                ErrorCode.VALIDATION_FAILED, "Unknown queue bucket"));
    }

    /**
     * Builds the page request: soonest first, id as tie-breaker.
     */
    private Pageable buildPageable(int page, int size) {
        Pageable pageable = ListQuerySupport.buildPageable(page, size, null, null,
                Map.of(SORT_SCHEDULED_AT, SORT_SCHEDULED_AT), SORT_SCHEDULED_AT, Sort.Direction.ASC);
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                pageable.getSort().and(Sort.by(Sort.Direction.ASC, "id")));
    }

    /**
     * The earliest due time (inclusive) a bucket holds.
     */
    private Instant lowerBound(FollowUpBucket followUpBucket, Instant now, Instant endOfToday) {
        if (followUpBucket == FollowUpBucket.TODAY) {
            return now;
        }
        return followUpBucket == FollowUpBucket.UPCOMING ? endOfToday : EARLIEST;
    }

    /**
     * The first due time (exclusive) a bucket no longer holds.
     */
    private Instant upperBound(FollowUpBucket followUpBucket, Instant now, Instant endOfToday) {
        if (followUpBucket == FollowUpBucket.OVERDUE) {
            return now;
        }
        return followUpBucket == FollowUpBucket.TODAY ? endOfToday : LATEST;
    }
}
