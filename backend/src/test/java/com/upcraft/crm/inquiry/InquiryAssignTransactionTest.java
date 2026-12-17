package com.upcraft.crm.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import tools.jackson.databind.JsonNode;

import com.upcraft.crm.engagement.service.HistoryRecorder;
import com.upcraft.crm.inquiry.support.AbstractInquiryIntegrationTest;

/**
 * IQ-12: assigning a person and moving the inquiry to ASSIGNED are one unit. When the second step fails, the assignment
 * and its history line are rolled back and the status stays as it was.
 */
class InquiryAssignTransactionTest extends AbstractInquiryIntegrationTest {

    @MockitoSpyBean
    private HistoryRecorder historyRecorder;

    // A failure while writing the status history line leaves no assignment, no extra history and the old status.
    @Test
    void assignInquiry_whenTheStatusStepFails_rollsTheAssignmentBack() throws Exception {
        Workspace workspace = createSeededWorkspace("Assign Rollback Workspace");
        JsonNode createdInquiry = newInquiry(workspace);
        UUID inquiryId = idOf(createdInquiry);
        UUID personId = newMemberUserId(workspace.tenantId());
        doThrow(new IllegalStateException("history failed")).when(historyRecorder).record(eq("INQUIRY"), any(),
                eq("INQUIRY_STATUS_CHANGED"), any(), any(), any());

        send(post(inquiryUrl(inquiryId, "assign")), workspace.adminBearer(),
                json(Map.of("assigneeUserId", personId.toString()))).andExpect(status().is5xxServerError());

        assertThat(countStoredRows("assignment", inquiryId)).isZero();
        assertThat(storedEventTypes(inquiryId)).isEqualTo("INQUIRY_CREATED");
        JsonNode storedInquiry = readBody(send(getRequest(inquiryUrl(inquiryId, "")), workspace.adminBearer(), null)
                .andExpect(status().isOk()).andReturn());
        assertThat(storedInquiry.get("status").get("code").asString()).isEqualTo("NEW");
        assertThat(storedInquiry.get("version").asLong()).isEqualTo(createdInquiry.get("version").asLong());
    }
}
