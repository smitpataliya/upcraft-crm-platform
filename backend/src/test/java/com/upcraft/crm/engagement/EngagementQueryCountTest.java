package com.upcraft.crm.engagement;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.EntityManagerFactory;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.engagement.dto.response.FollowUpResponseDTO;
import com.upcraft.crm.engagement.dto.response.TimelinePageResponseDTO;
import com.upcraft.crm.engagement.service.FollowUpQueueService;
import com.upcraft.crm.engagement.service.FollowUpService;
import com.upcraft.crm.engagement.service.NoteService;
import com.upcraft.crm.iam.access.PageCode;
import com.upcraft.crm.engagement.service.TimelineService;
import com.upcraft.crm.engagement.support.AbstractEngagementIntegrationTest;
import com.upcraft.crm.engagement.support.TestParentLookup;

/**
 * Reading the timeline or the notes takes a fixed number of statements however long the history is (no count query, no
 * query per line). Counted with Hibernate's statistics, which this class switches on.
 */
class EngagementQueryCountTest extends AbstractEngagementIntegrationTest {

    private static final int EVENT_COUNT = 150;
    private static final int PAGE_SIZE = 50;
    // The tenant binding (set_config) that opens every transaction, then the one query for the page. The parent check
    // is answered in memory by the test lookup; a real parent module adds its own lookup query.
    private static final int MAXIMUM_STATEMENTS_FOR_ONE_TIMELINE_PAGE = 2;
    // The tenant binding, the page query and the count query of a numbered page.
    private static final int MAXIMUM_STATEMENTS_FOR_ONE_NOTE_PAGE = 3;
    private static final int FOLLOW_UP_COUNT = 12;
    // The tenant binding, the page query, the count query, the contact links, the contact names and the list items.
    private static final int MAXIMUM_STATEMENTS_FOR_ONE_FOLLOW_UP_PAGE = 6;

    @Autowired
    private FollowUpService followUpService;

    @Autowired
    private FollowUpQueueService followUpQueueService;

    @Autowired
    private TimelineService timelineService;

    @Autowired
    private NoteService noteService;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    /**
     * Switches Hibernate's statistics on for this class's application context.
     *
     * @param dynamicPropertyRegistry registry that receives the setting
     */
    @DynamicPropertySource
    static void registerStatisticsProperty(DynamicPropertyRegistry dynamicPropertyRegistry) {
        dynamicPropertyRegistry.add("spring.jpa.properties.hibernate.generate_statistics", () -> "true");
    }

    // A page of 50 out of 150 lines is one query (plus the tenant binding), and a page of notes is two.
    @Test
    void readTimelineAndNotes_withLongHistory_useAFixedNumberOfStatements() throws Exception {
        Workspace workspace = createWorkspace("Engagement Query Count Workspace");
        UUID parentId = newParent(workspace);
        for (int eventNumber = 0; eventNumber < EVENT_COUNT; eventNumber++) {
            executeSuperuserUpdate("insert into history_event (id, tenant_id, parent_type, parent_id, event_type, "
                    + "occurred_at, summary) values (?, ?, ?, ?, 'NOTE_ADDED', ?, 'Note added')", UUID.randomUUID(),
                    workspace.tenantId(), TestParentLookup.TEST_PARENT_TYPE, parentId,
                    Timestamp.from(Instant.parse("2026-12-01T10:00:00Z").plusSeconds(eventNumber)));
            addNoteRowAsSuperuser(workspace.tenantId(), parentId);
        }
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();

        statistics.clear();
        TimelinePageResponseDTO timelinePage = tenantTaskRunner.callAs(workspace.tenantId(),
                () -> timelineService.readTimeline(TestParentLookup.TEST_PARENT_TYPE, parentId, null, null,
                        PAGE_SIZE));
        long timelineStatements = statistics.getPrepareStatementCount();
        statistics.clear();
        tenantTaskRunner.callAs(workspace.tenantId(),
                () -> noteService.listNotes(TestParentLookup.TEST_PARENT_TYPE, parentId, 0, PAGE_SIZE));
        long noteStatements = statistics.getPrepareStatementCount();

        assertThat(timelinePage.content()).hasSize(PAGE_SIZE);
        assertThat(timelinePage.nextCursor()).isNotNull();
        assertThat(timelineStatements).isLessThanOrEqualTo(MAXIMUM_STATEMENTS_FOR_ONE_TIMELINE_PAGE);
        assertThat(noteStatements).isLessThanOrEqualTo(MAXIMUM_STATEMENTS_FOR_ONE_NOTE_PAGE);
    }

    // A page of follow-ups (with their contacts and list items) and a page of the queue take a fixed number of
    // statements, not one per row.
    @Test
    void readFollowUpsAndQueue_useAFixedNumberOfStatements() throws Exception {
        Workspace workspace = createSeededWorkspace("Follow-up Query Count Workspace");
        UUID parentId = newParent(workspace);
        List<String> contactIds = List.of(newContactId(workspace).toString(), newContactId(workspace).toString());
        for (int followUpNumber = 1; followUpNumber <= FOLLOW_UP_COUNT; followUpNumber++) {
            Map<String, Object> fields = followUpFields(workspace.tenantId(),
                    Instant.now().plus(Duration.ofDays(followUpNumber)));
            fields.put("contactIds", contactIds);
            createFollowUp(workspace.adminBearer(), parentId, fields);
        }
        UUID adminUserId = UUID.fromString(readSuperuserString("select assignee_user_id::text from follow_up "
                + "where tenant_id = ? limit 1", workspace.tenantId()));
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();

        statistics.clear();
        PageResponseDTO<FollowUpResponseDTO> listedPage = tenantTaskRunner.callAs(workspace.tenantId(),
                () -> followUpService.listFollowUps(TestParentLookup.TEST_PARENT_TYPE, parentId, 0, FOLLOW_UP_COUNT));
        long listStatements = statistics.getPrepareStatementCount();
        statistics.clear();
        PageResponseDTO<FollowUpResponseDTO> queuePage = tenantTaskRunner.callAs(workspace.tenantId(),
                () -> followUpQueueService.readQueue(null, adminUserId, Set.of(PageCode.CONTACTS), 0,
                        FOLLOW_UP_COUNT));
        long queueStatements = statistics.getPrepareStatementCount();

        assertThat(listedPage.content()).hasSize(FOLLOW_UP_COUNT);
        assertThat(listedPage.content().get(0).contacts()).hasSize(2);
        assertThat(queuePage.content()).hasSize(FOLLOW_UP_COUNT);
        assertThat(listStatements).isLessThanOrEqualTo(MAXIMUM_STATEMENTS_FOR_ONE_FOLLOW_UP_PAGE);
        assertThat(queueStatements).isLessThanOrEqualTo(MAXIMUM_STATEMENTS_FOR_ONE_FOLLOW_UP_PAGE);
    }

    /**
     * Adds one note row as superuser, so the test does not pay for 150 requests.
     */
    private void addNoteRowAsSuperuser(UUID tenantId, UUID parentId) {
        executeSuperuserUpdate("insert into note (id, tenant_id, parent_type, parent_id, body) values (?, ?, ?, ?, ?)",
                UUID.randomUUID(), tenantId, TestParentLookup.TEST_PARENT_TYPE, parentId, "Bulk note");
    }
}
