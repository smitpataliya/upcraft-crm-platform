package com.upcraft.crm.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

import com.upcraft.crm.inquiry.support.AbstractInquiryIntegrationTest;

/**
 * IQ-4: the summary counts per status item and per status group equal what the list returns for the same filter-free
 * view, and an empty workspace gets zero counts.
 */
class InquirySummaryTest extends AbstractInquiryIntegrationTest {

    // An empty workspace has a total of zero and no rows.
    @Test
    void getSummary_withoutInquiries_isEmpty() throws Exception {
        Workspace workspace = createSeededWorkspace("Empty Summary Workspace");

        JsonNode summary = readBody(send(getRequest(INQUIRIES_URL + "/summary"), workspace.adminBearer(), null)
                .andExpect(status().isOk()).andReturn());

        assertThat(summary.get("totalCount").asLong()).isZero();
        assertThat(summary.get("statusCounts")).isEmpty();
        assertThat(summary.get("categoryCounts")).isEmpty();
    }

    // Each count equals the total the list reports when filtered by the same status item or group.
    @Test
    void getSummary_withInquiriesInSeveralStatuses_matchesTheListCounts() throws Exception {
        Workspace workspace = createSeededWorkspace("Summary Workspace");
        JsonNode firstInquiry = newInquiry(workspace);
        JsonNode secondInquiry = newInquiry(workspace);
        JsonNode thirdInquiry = newInquiry(workspace);
        newInquiry(workspace);
        assignInquiry(workspace.adminBearer(), idOf(firstInquiry), newMemberUserId(workspace.tenantId()));
        send(post(inquiryUrl(idOf(secondInquiry), "close")), workspace.adminBearer(), json(Map.of(
                "reason", "Not relevant", "version", secondInquiry.get("version").asLong())))
                .andExpect(status().isOk());
        send(post(inquiryUrl(idOf(thirdInquiry), "status")), workspace.adminBearer(), json(Map.of(
                "statusItemId", itemIdOf(workspace.tenantId(), STATUS_LIST, "IN_PROGRESS").toString(),
                "version", thirdInquiry.get("version").asLong()))).andExpect(status().isOk());

        JsonNode summary = readBody(send(getRequest(INQUIRIES_URL + "/summary"), workspace.adminBearer(), null)
                .andExpect(status().isOk()).andReturn());

        assertThat(summary.get("totalCount").asLong()).isEqualTo(4);
        Map<String, Long> categoryCounts = new HashMap<>();
        summary.get("categoryCounts").forEach(entry -> categoryCounts.put(entry.get("category").asString(),
                entry.get("inquiryCount").asLong()));
        assertThat(categoryCounts).containsEntry("OPEN", 1L).containsEntry("ACTIVE", 2L)
                .containsEntry("CLOSED", 1L).hasSize(3);
        for (JsonNode statusCount : summary.get("statusCounts")) {
            UUID statusItemId = UUID.fromString(statusCount.get("statusItemId").asString());
            assertThat(totalOfList(workspace, "status", statusItemId.toString()))
                    .isEqualTo(statusCount.get("inquiryCount").asLong());
        }
        for (Map.Entry<String, Long> categoryCount : categoryCounts.entrySet()) {
            assertThat(totalOfList(workspace, "category", categoryCount.getKey()))
                    .isEqualTo(categoryCount.getValue());
        }
    }

    // Another workspace's inquiries are not counted.
    @Test
    void getSummary_withTwoWorkspaces_countsOnlyTheCallersInquiries() throws Exception {
        Workspace firstWorkspace = createSeededWorkspace("Summary Isolation One");
        Workspace secondWorkspace = createSeededWorkspace("Summary Isolation Two");
        newInquiry(firstWorkspace);
        newInquiry(firstWorkspace);

        JsonNode secondSummary = readBody(send(getRequest(INQUIRIES_URL + "/summary"),
                secondWorkspace.adminBearer(), null).andExpect(status().isOk()).andReturn());

        assertThat(secondSummary.get("totalCount").asLong()).isZero();
    }

    /**
     * Reads the total the list reports for one filter.
     */
    private long totalOfList(Workspace workspace, String parameterName, String parameterValue) throws Exception {
        JsonNode page = readBody(send(getRequest(INQUIRIES_URL).param(parameterName, parameterValue),
                workspace.adminBearer(), null).andExpect(status().isOk()).andReturn());
        return page.get("totalElements").asLong();
    }
}
