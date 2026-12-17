package com.upcraft.crm.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

import com.upcraft.crm.inquiry.support.AbstractInquiryIntegrationTest;

/**
 * IQ-1: a manual create gives number INQ-000001, status NEW, source MANUAL, one history line and one audit entry; the next
 * is INQ-000002; numbers are per workspace and gap-free under 20 parallel creates; a refused create leaves no gap.
 */
class InquiryNumberingTest extends AbstractInquiryIntegrationTest {

    private static final int PARALLEL_CREATE_COUNT = 20;

    // The first inquiry of a workspace, with everything the create must write.
    @Test
    void createInquiry_firstOfWorkspace_getsNumberOneStatusNewOneHistoryLineAndOneAuditEntry() throws Exception {
        Workspace workspace = createSeededWorkspace("First Inquiry Workspace");

        JsonNode createdInquiry = newInquiry(workspace);

        assertThat(createdInquiry.get("number").asString()).isEqualTo("INQ-000001");
        assertThat(createdInquiry.get("source").asString()).isEqualTo("MANUAL");
        assertThat(createdInquiry.get("status").get("code").asString()).isEqualTo("NEW");
        assertThat(createdInquiry.get("status").get("category").asString()).isEqualTo("OPEN");
        assertThat(createdInquiry.get("queryType").get("code").asString()).isEqualTo("GENERAL");
        assertThat(createdInquiry.get("requesterEmail").asString()).isEqualTo("priya.sharma@example.test");
        UUID inquiryId = idOf(createdInquiry);
        assertThat(storedEventTypes(inquiryId)).isEqualTo("INQUIRY_CREATED");
        assertThat(countAuditEntries(inquiryId)).isEqualTo(1);
        assertThat(newInquiry(workspace).get("number").asString()).isEqualTo("INQ-000002");
    }

    // The email is stored in lower case and the text is trimmed.
    @Test
    void createInquiry_withMixedCaseEmailAndPaddedText_storesLowerCaseEmailAndTrimmedText() throws Exception {
        Workspace workspace = createSeededWorkspace("Clean Text Workspace");
        Map<String, Object> fields = inquiryFields(workspace.tenantId());
        fields.put("requesterEmail", "Priya.Sharma@Example.TEST");
        fields.put("requesterName", "  Priya Sharma  ");
        fields.put("companyName", "   ");

        JsonNode createdInquiry = createInquiry(workspace.adminBearer(), fields);

        assertThat(createdInquiry.get("requesterEmail").asString()).isEqualTo("priya.sharma@example.test");
        assertThat(createdInquiry.get("requesterName").asString()).isEqualTo("Priya Sharma");
        assertThat(createdInquiry.has("companyName") && !createdInquiry.get("companyName").isNull()).isFalse();
    }

    // Numbers count per workspace: a second workspace starts at 1 too.
    @Test
    void createInquiry_inTwoWorkspaces_countsEachWorkspaceSeparately() throws Exception {
        Workspace firstWorkspace = createSeededWorkspace("Numbering One");
        Workspace secondWorkspace = createSeededWorkspace("Numbering Two");

        newInquiry(firstWorkspace);
        newInquiry(firstWorkspace);

        assertThat(newInquiry(secondWorkspace).get("number").asString()).isEqualTo("INQ-000001");
    }

    // 20 creates at the same moment get 20 different numbers with no gap.
    @Test
    void createInquiry_twentyInParallel_giveNumbersOneToTwentyWithoutGap() throws Exception {
        Workspace workspace = createSeededWorkspace("Parallel Numbering Workspace");
        String body = json(inquiryFields(workspace.tenantId()));
        List<Callable<Integer>> requests = new ArrayList<>();
        for (int requestIndex = 0; requestIndex < PARALLEL_CREATE_COUNT; requestIndex++) {
            requests.add(() -> statusOf(post(INQUIRIES_URL), workspace.adminBearer(), body));
        }

        List<Integer> statuses = runInParallel(requests);

        assertThat(statuses).hasSize(PARALLEL_CREATE_COUNT).containsOnly(201);
        String storedNumbers = readSuperuserString(
                "select string_agg(number, ',' order by number) from inquiry where tenant_id = ?",
                workspace.tenantId());
        List<String> expectedNumbers = new ArrayList<>();
        for (int numberValue = 1; numberValue <= PARALLEL_CREATE_COUNT; numberValue++) {
            expectedNumbers.add(String.format("INQ-%06d", numberValue));
        }
        assertThat(storedNumbers).isEqualTo(String.join(",", expectedNumbers));
    }

    // A refused create (unknown query type) stores nothing and takes no number: the next create is still number 1.
    @Test
    void createInquiry_refusedForUnknownQueryType_leavesNoGapAndStoresNothing() throws Exception {
        Workspace workspace = createSeededWorkspace("No Gap Workspace");
        Map<String, Object> badFields = inquiryFields(workspace.tenantId());
        badFields.put("queryTypeItemId", UUID.randomUUID().toString());

        send(post(INQUIRIES_URL), workspace.adminBearer(), json(badFields)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INQUIRY_MASTER_ITEM_INVALID"));

        assertThat(countStoredInquiries(workspace.tenantId())).isZero();
        assertThat(newInquiry(workspace).get("number").asString()).isEqualTo("INQ-000001");
    }

    // A create without the required fields is refused with the field list and stores nothing.
    @Test
    void createInquiry_withoutRequiredFields_answers400AndStoresNothing() throws Exception {
        Workspace workspace = createSeededWorkspace("Invalid Create Workspace");

        send(post(INQUIRIES_URL), workspace.adminBearer(), json(Map.of("subject", "Only a subject")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        assertThat(countStoredInquiries(workspace.tenantId())).isZero();
    }
}
