package com.upcraft.crm.engagement.service.impl;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.criteria.Predicate;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.BadRequestException;
import com.upcraft.crm.engagement.config.CrmEngagementProperties;
import com.upcraft.crm.engagement.dto.response.TimelineEventResponseDTO;
import com.upcraft.crm.engagement.dto.response.TimelinePageResponseDTO;
import com.upcraft.crm.engagement.entity.HistoryEventEntity;
import com.upcraft.crm.engagement.mapper.EngagementMapper;
import com.upcraft.crm.engagement.repository.HistoryEventRepository;
import com.upcraft.crm.engagement.service.TimelineService;

/**
 * Reads the history timeline of a parent record, newest first, by position (time and id) instead of page number. One
 * query per page: it asks for one line more than the page size, and that extra line only tells whether an older page
 * exists, so no count query is needed however long the history is.
 */
@Service
public class TimelineServiceImpl implements TimelineService {

    private static final int MAXIMUM_EVENT_TYPE_FILTERS = 20;
    private static final String EVENT_TYPE_PATTERN = "^[A-Z][A-Z0-9_]{0,59}$";
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "occurredAt")
            .and(Sort.by(Sort.Direction.DESC, "id"));

    private final HistoryEventRepository historyEventRepository;
    private final EngagementParentResolver engagementParentResolver;
    private final EngagementMapper engagementMapper;
    private final CrmEngagementProperties crmEngagementProperties;
    private final TransactionTemplate readOnlyTransactionTemplate;

    /**
     * Creates the service.
     *
     * @param historyEventRepository reads history lines
     * @param engagementParentResolver checks the parent
     * @param engagementMapper converts rows to response DTOs
     * @param crmEngagementProperties holds the default and the largest page size
     * @param platformTransactionManager the tenant-aware transaction manager
     */
    public TimelineServiceImpl(HistoryEventRepository historyEventRepository,
            EngagementParentResolver engagementParentResolver, EngagementMapper engagementMapper,
            CrmEngagementProperties crmEngagementProperties, PlatformTransactionManager platformTransactionManager) {
        this.historyEventRepository = historyEventRepository;
        this.engagementParentResolver = engagementParentResolver;
        this.engagementMapper = engagementMapper;
        this.crmEngagementProperties = crmEngagementProperties;
        this.readOnlyTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.readOnlyTransactionTemplate.setReadOnly(true);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public TimelinePageResponseDTO readTimeline(String parentType, UUID parentId, Set<String> eventTypes,
            String cursor, Integer size) {
        int pageSize = resolvePageSize(size);
        assertEventTypesUsable(eventTypes);
        TimelineCursor startAfter = cursor == null || cursor.isBlank() ? null : TimelineCursor.decode(cursor);
        Specification<HistoryEventEntity> filter = buildFilter(parentType, parentId, eventTypes, startAfter);
        return readOnlyTransactionTemplate.execute(transactionStatus -> {
            engagementParentResolver.requireParent(parentType, parentId);
            List<HistoryEventEntity> foundEvents = historyEventRepository
                    .findBy(filter, query -> query.sortBy(NEWEST_FIRST).limit(pageSize + 1).all());
            boolean hasOlderPage = foundEvents.size() > pageSize;
            List<HistoryEventEntity> pageEvents = hasOlderPage ? foundEvents.subList(0, pageSize) : foundEvents;
            List<TimelineEventResponseDTO> eventResponses = pageEvents.stream()
                    .map(engagementMapper::toTimelineEventResponse).toList();
            return new TimelinePageResponseDTO(eventResponses,
                    hasOlderPage ? cursorAfter(pageEvents.get(pageSize - 1)) : null, pageSize);
        });
    }

    /**
     * Uses the configured default when the caller named no size and refuses a size outside 1 to the configured maximum.
     */
    private int resolvePageSize(Integer requestedSize) {
        if (requestedSize == null) {
            return crmEngagementProperties.timelineDefaultPageSize();
        }
        if (requestedSize < 1 || requestedSize > crmEngagementProperties.timelineMaxPageSize()) {
            throw new BadRequestException(ErrorCode.VALIDATION_FAILED, "Timeline page size out of range");
        }
        return requestedSize;
    }

    /**
     * Refuses a type filter that is too long or holds anything but event codes.
     */
    private void assertEventTypesUsable(Set<String> eventTypes) {
        if (eventTypes == null) {
            return;
        }
        boolean isUsable = eventTypes.size() <= MAXIMUM_EVENT_TYPE_FILTERS
                && eventTypes.stream().allMatch(eventType -> eventType.matches(EVENT_TYPE_PATTERN));
        if (!isUsable) {
            throw new BadRequestException(ErrorCode.VALIDATION_FAILED, "Unusable timeline type filter");
        }
    }

    /**
     * Builds the filter: the parent, the optional event types, and the position after the cursor (older than its time,
     * or the same instant with a smaller id).
     */
    private Specification<HistoryEventEntity> buildFilter(String parentType, UUID parentId, Set<String> eventTypes,
            TimelineCursor startAfter) {
        Specification<HistoryEventEntity> filter = (root, query, criteriaBuilder) -> criteriaBuilder.and(
                criteriaBuilder.equal(root.get("parentType"), parentType),
                criteriaBuilder.equal(root.get("parentId"), parentId));
        if (eventTypes != null && !eventTypes.isEmpty()) {
            filter = filter.and((root, query, criteriaBuilder) -> root.get("eventType").in(eventTypes));
        }
        if (startAfter != null) {
            filter = filter.and(positionAfter(startAfter));
        }
        return filter;
    }

    /**
     * The lines older than the cursor: an earlier instant, or the same instant with a smaller id.
     */
    private Specification<HistoryEventEntity> positionAfter(TimelineCursor startAfter) {
        return (root, query, criteriaBuilder) -> {
            Predicate olderInstant = criteriaBuilder.lessThan(root.<Instant>get("occurredAt"),
                    startAfter.occurredAt());
            Predicate sameInstantSmallerId = criteriaBuilder.and(
                    criteriaBuilder.equal(root.get("occurredAt"), startAfter.occurredAt()),
                    criteriaBuilder.lessThan(root.<UUID>get("id"), startAfter.eventId()));
            return criteriaBuilder.or(olderInstant, sameInstantSmallerId);
        };
    }

    /**
     * Makes the cursor text that points just after the given line.
     */
    private String cursorAfter(HistoryEventEntity lastShownEvent) {
        return new TimelineCursor(lastShownEvent.getOccurredAt(), lastShownEvent.getId()).encode();
    }
}
