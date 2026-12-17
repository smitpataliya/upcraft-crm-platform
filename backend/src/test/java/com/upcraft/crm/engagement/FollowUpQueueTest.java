package com.upcraft.crm.engagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.engagement.support.AbstractEngagementIntegrationTest;

/**
 * EN-8 (the queue part) and the "my follow-ups" queue itself: overdue, today and upcoming never overlap and together
 * hold every open follow-up of the person; finished follow-ups are not in it; a member sees only the kinds of record
 * whose page they may read; another workspace's follow-ups never appear. The queue's time zone is set so that it is
 * about noon there when the tests run, so "today" holds the next hours whatever the real time of day is.
 */
class FollowUpQueueTest extends AbstractEngagementIntegrationTest {

    private static final String QUEUE_URL = "/api/v1/follow-ups";
    private static final int HOURS_AT_NOON = 12;

    /**
     * Puts the queue's time zone where it is about noon now, so the rest of today is hours long.
     *
     * @param dynamicPropertyRegistry registry that receives the setting
     */
    @DynamicPropertySource
    static void registerNoonZone(DynamicPropertyRegistry dynamicPropertyRegistry) {
        int utcHour = ZonedDateTime.now(ZoneOffset.UTC).getHour();
        ZoneOffset noonOffset = ZoneOffset.ofHours(HOURS_AT_NOON - utcHour);
        dynamicPropertyRegistry.add("crm.engagement.queue-zone", noonOffset::getId);
    }

    // The three buckets split the open follow-ups of a person exactly; a finished one is in none of them.
    @Test
    void queue_splitsOpenFollowUpsIntoOverdueTodayAndUpcoming() throws Exception {
        Workspace workspace = createSeededWorkspace("Queue Workspace");
        UUID parentId = newParent(workspace);
        String overdueId = schedule(workspace, parentId, "Overdue one", Instant.now().minus(Duration.ofDays(1)));
        String todayId = schedule(workspace, parentId, "Today one", Instant.now().plus(Duration.ofMinutes(30)));
        String upcomingId = schedule(workspace, parentId, "Upcoming one", Instant.now().plus(Duration.ofDays(3)));
        String cancelledId = schedule(workspace, parentId, "Cancelled one", Instant.now().minus(Duration.ofDays(2)));
        cancel(workspace, parentId, cancelledId);

        assertThat(queueIds(workspace.adminBearer(), "bucket=overdue")).containsExactly(overdueId);
        assertThat(queueIds(workspace.adminBearer(), "bucket=today")).containsExactly(todayId);
        assertThat(queueIds(workspace.adminBearer(), "bucket=upcoming")).containsExactly(upcomingId);
        assertThat(queueIds(workspace.adminBearer(), "")).containsExactly(overdueId, todayId, upcomingId);
        assertThat(queueIds(workspace.adminBearer(), "bucket=OVERDUE")).containsExactly(overdueId);
    }

    // The queue shows the caller's own follow-ups unless another person is asked for.
    @Test
    void queue_showsOwnFollowUpsByDefaultAndAnotherPersonOnRequest() throws Exception {
        Workspace workspace = createSeededWorkspace("Queue Person Workspace");
        UUID parentId = newParent(workspace);
        UUID colleague = newMemberUserId(workspace.tenantId());
        String ownId = schedule(workspace, parentId, "Mine", Instant.now().plus(Duration.ofDays(1)));
        Map<String, Object> forColleague = followUpFields(workspace.tenantId(), Instant.now().plus(Duration.ofDays(1)));
        forColleague.put("assigneeUserId", colleague.toString());
        String colleagueId = createFollowUp(workspace.adminBearer(), parentId, forColleague).get("id").asString();

        assertThat(queueIds(workspace.adminBearer(), "")).containsExactly(ownId);
        assertThat(queueIds(workspace.adminBearer(), "assigneeId=" + colleague)).containsExactly(colleagueId);
    }

    // The pages are stable: 5 follow-ups read in pages of 2 come back as 2, 2, 1 with no repeat, soonest first.
    @Test
    void queue_pagesAreStableAndOrderedBySoonestFirst() throws Exception {
        Workspace workspace = createSeededWorkspace("Queue Paging Workspace");
        UUID parentId = newParent(workspace);
        List<String> expectedOrder = new ArrayList<>();
        for (int dayNumber = 1; dayNumber <= 5; dayNumber++) {
            expectedOrder.add(schedule(workspace, parentId, "Day " + dayNumber,
                    Instant.now().plus(Duration.ofDays(dayNumber))));
        }

        List<String> readIds = new ArrayList<>();
        List<Integer> pageSizes = new ArrayList<>();
        for (int pageNumber = 0; pageNumber < 3; pageNumber++) {
            List<String> pageIds = queueIds(workspace.adminBearer(), "page=" + pageNumber + "&size=2");
            pageSizes.add(pageIds.size());
            readIds.addAll(pageIds);
        }

        assertThat(pageSizes).containsExactly(2, 2, 1);
        assertThat(readIds).containsExactlyElementsOf(expectedOrder);
    }

    // EN-8: a member sees only the kinds of record they may read; with no right on the page the queue is empty.
    @Test
    void queue_hidesKindsOfRecordTheCallerMayNotRead() throws Exception {
        Workspace workspace = createSeededWorkspace("Queue Access Workspace");
        UUID parentId = newParent(workspace);
        schedule(workspace, parentId, "Visible to readers", Instant.now().plus(Duration.ofDays(1)));
        String readerBearer = memberBearer(workspace.tenantId(), grant(GUARDING_PAGE, true, false));
        String outsiderBearer = memberBearer(workspace.tenantId(), grant("LEADS", true, true));

        send(getRequest(QUEUE_URL + "?assigneeId=" + adminUserId(workspace.tenantId())), readerBearer, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        send(getRequest(QUEUE_URL + "?assigneeId=" + adminUserId(workspace.tenantId())), outsiderBearer, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    // Another workspace's follow-ups never appear, even when its person id is asked for.
    @Test
    void queue_neverShowsAnotherWorkspace() throws Exception {
        Workspace workspace = createSeededWorkspace("Queue Own Workspace");
        Workspace otherWorkspace = createSeededWorkspace("Queue Other Workspace");
        schedule(otherWorkspace, newParent(otherWorkspace), "Secret", Instant.now().plus(Duration.ofDays(1)));

        send(getRequest(QUEUE_URL + "?assigneeId=" + adminUserId(otherWorkspace.tenantId())),
                workspace.adminBearer(), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    // An unknown bucket and an oversize page are refused with 400; no sign-in gets 401.
    @Test
    void queue_refusesBadInput() throws Exception {
        Workspace workspace = createSeededWorkspace("Queue Input Workspace");

        send(getRequest(QUEUE_URL + "?bucket=someday"), workspace.adminBearer(), null)
                .andExpect(status().isBadRequest());
        send(getRequest(QUEUE_URL + "?size=101"), workspace.adminBearer(), null).andExpect(status().isBadRequest());
        mockMvc.perform(getRequest(QUEUE_URL)).andExpect(status().isUnauthorized());
    }

    /**
     * Schedules a follow-up for the admin and returns its id.
     */
    private String schedule(Workspace workspace, UUID parentId, String subject, Instant dueAt) throws Exception {
        Map<String, Object> fields = followUpFields(workspace.tenantId(), dueAt);
        fields.put("subject", subject);
        return createFollowUp(workspace.adminBearer(), parentId, fields).get("id").asString();
    }

    /**
     * Cancels a follow-up through the endpoint.
     */
    private void cancel(Workspace workspace, UUID parentId, String followUpId) throws Exception {
        long version = Long.parseLong(readSuperuserString("select version::text from follow_up where id = ?::uuid",
                followUpId));
        send(post(followUpActionUrl(parentId, followUpId, "cancel")), workspace.adminBearer(),
                json(Map.of("version", version))).andExpect(status().isOk());
    }

    /**
     * Reads the queue and lists the follow-up ids in the order shown.
     */
    private List<String> queueIds(String bearer, String query) throws Exception {
        JsonNode page = readBody(send(getRequest(QUEUE_URL + "?" + query), bearer, null)
                .andExpect(status().isOk()).andReturn());
        List<String> ids = new ArrayList<>();
        page.get("content").forEach(followUp -> ids.add(followUp.get("id").asString()));
        return ids;
    }

    /**
     * Finds the account id of the workspace's admin (the person the default queue belongs to).
     */
    private UUID adminUserId(UUID tenantId) {
        return UUID.fromString(readSuperuserString("select membership.user_id::text from tenant_membership "
                + "membership where membership.tenant_id = ? order by membership.created_at limit 1", tenantId));
    }
}
