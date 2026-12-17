package com.upcraft.crm.engagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.engagement.support.AbstractEngagementIntegrationTest;
import com.upcraft.crm.engagement.support.TestParentLookup;

/**
 * EN-6: the timeline is read newest first by position, so pages are stable: no line repeated or missed, also when lines
 * share an instant and when new lines arrive between two page reads. The page size is capped.
 */
class TimelinePagingTest extends AbstractEngagementIntegrationTest {

    private static final int EVENT_COUNT = 120;
    private static final int EVENTS_PER_INSTANT = 3;
    private static final int PAGE_SIZE = 50;
    private static final Instant FIRST_INSTANT = Instant.parse("2026-12-01T10:00:00Z");

    // EN-6: 120 lines with ties on the instant read in pages of 50 come back as 50, 50, 20 in database order.
    @Test
    void readTimeline_with120Events_pagesAreStableAndComplete() throws Exception {
        Workspace workspace = createWorkspace("Timeline Workspace");
        UUID parentId = newParent(workspace);
        insertEvents(workspace.tenantId(), parentId);
        List<String> expectedIds = expectedIdsNewestFirst(parentId, null);

        List<List<String>> pages = readAllPages(workspace.adminBearer(), parentId, "size=" + PAGE_SIZE);

        assertThat(pages).extracting(List::size).containsExactly(PAGE_SIZE, PAGE_SIZE, EVENT_COUNT - 2 * PAGE_SIZE);
        List<String> readIds = pages.stream().flatMap(List::stream).toList();
        assertThat(readIds).containsExactlyElementsOf(expectedIds).doesNotHaveDuplicates();
    }

    // A line that arrives after page one was read does not shift page two.
    @Test
    void readTimeline_whenANewEventArrivesBetweenPages_secondPageIsUnchanged() throws Exception {
        Workspace workspace = createWorkspace("Moving Timeline Workspace");
        UUID parentId = newParent(workspace);
        insertEvents(workspace.tenantId(), parentId);
        List<String> expectedIds = expectedIdsNewestFirst(parentId, null);
        JsonNode firstPage = readPage(workspace.adminBearer(), parentId, "size=" + PAGE_SIZE);

        addNote(workspace.adminBearer(), parentId, "Arrived while the user scrolled");
        JsonNode secondPage = readPage(workspace.adminBearer(), parentId,
                "size=" + PAGE_SIZE + "&cursor=" + firstPage.get("nextCursor").asString());

        assertThat(idsOf(secondPage)).containsExactlyElementsOf(expectedIds.subList(PAGE_SIZE, 2 * PAGE_SIZE));
    }

    // Without a size the configured default (50) is used; a type filter keeps only the chosen codes.
    @Test
    void readTimeline_withDefaultSizeAndTypeFilter_usesTheDefaultAndFilters() throws Exception {
        Workspace workspace = createWorkspace("Filtered Timeline Workspace");
        UUID parentId = newParent(workspace);
        insertEvents(workspace.tenantId(), parentId);

        JsonNode defaultPage = readPage(workspace.adminBearer(), parentId, "");
        List<List<String>> noteEventPages = readAllPages(workspace.adminBearer(), parentId,
                "types=NOTE_ADDED&size=" + PAGE_SIZE);

        assertThat(defaultPage.get("content").size()).isEqualTo(PAGE_SIZE);
        assertThat(noteEventPages.stream().mapToInt(List::size).sum()).isEqualTo(EVENT_COUNT / 2);
        assertThat(noteEventPages.stream().flatMap(List::stream).toList())
                .containsExactlyElementsOf(expectedIdsNewestFirst(parentId, "NOTE_ADDED"));
    }

    // A timeline with no lines is an empty page with no cursor.
    @Test
    void readTimeline_whenParentHasNoEvents_returnsEmptyPageWithoutCursor() throws Exception {
        Workspace workspace = createWorkspace("Empty Timeline Workspace");
        UUID parentId = newParent(workspace);

        JsonNode page = readPage(workspace.adminBearer(), parentId, "");

        assertThat(page.get("content")).isEmpty();
        assertThat(page.path("nextCursor").isMissingNode() || page.path("nextCursor").isNull()).isTrue();
    }

    // A size above the maximum, a size of zero, a made-up cursor and a lower-case type are all refused with 400.
    @Test
    void readTimeline_whenInputIsNotUsable_returns400() throws Exception {
        Workspace workspace = createWorkspace("Refused Timeline Workspace");
        UUID parentId = newParent(workspace);

        for (String query : List.of("size=101", "size=0", "size=-5", "cursor=not-a-cursor", "types=note_added",
                "cursor=" + "A".repeat(300))) {
            send(getRequest(engagementUrl(parentId, "timeline") + "?" + query), workspace.adminBearer(), null)
                    .andExpect(status().isBadRequest());
        }
    }

    /**
     * Inserts 120 lines as superuser: alternating two event codes, three lines per instant so the id breaks the tie.
     */
    private void insertEvents(UUID tenantId, UUID parentId) {
        for (int eventNumber = 0; eventNumber < EVENT_COUNT; eventNumber++) {
            String eventType = eventNumber % 2 == 0 ? "NOTE_ADDED" : "ASSIGNEE_ADDED";
            Instant occurredAt = FIRST_INSTANT.plusSeconds(eventNumber / EVENTS_PER_INSTANT);
            executeSuperuserUpdate("insert into history_event (id, tenant_id, parent_type, parent_id, event_type, "
                    + "occurred_at, summary) values (?, ?, ?, ?, ?, ?, ?)", UUID.randomUUID(), tenantId,
                    TestParentLookup.TEST_PARENT_TYPE, parentId, eventType, Timestamp.from(occurredAt),
                    "Event " + eventNumber);
        }
    }

    /**
     * Asks the database for the expected order: newest first, the larger id first within one instant.
     */
    private List<String> expectedIdsNewestFirst(UUID parentId, String eventType) {
        String filter = eventType == null ? "" : " and event_type = '" + eventType + "'";
        String joinedIds = readSuperuserString("select string_agg(id::text, ',' order by occurred_at desc, id desc) "
                + "from history_event where parent_id = ?" + filter, parentId);
        return Arrays.asList(joinedIds.split(","));
    }

    /**
     * Reads every page by following the cursor until there is none; returns the ids of each page.
     */
    private List<List<String>> readAllPages(String bearer, UUID parentId, String firstQuery) throws Exception {
        List<List<String>> pages = new ArrayList<>();
        String query = firstQuery;
        while (query != null) {
            JsonNode page = readPage(bearer, parentId, query);
            pages.add(idsOf(page));
            JsonNode nextCursor = page.path("nextCursor");
            query = nextCursor.isMissingNode() || nextCursor.isNull() ? null
                    : firstQuery + "&cursor=" + nextCursor.asString();
        }
        return pages;
    }

    /**
     * Reads one page of the timeline.
     */
    private JsonNode readPage(String bearer, UUID parentId, String query) throws Exception {
        return readBody(send(getRequest(engagementUrl(parentId, "timeline") + "?" + query), bearer, null)
                .andExpect(status().isOk()).andReturn());
    }

    /**
     * Lists the event ids of a page in the order shown.
     */
    private List<String> idsOf(JsonNode page) {
        List<String> ids = new ArrayList<>();
        page.get("content").forEach(event -> ids.add(event.get("id").asString()));
        return ids;
    }
}
