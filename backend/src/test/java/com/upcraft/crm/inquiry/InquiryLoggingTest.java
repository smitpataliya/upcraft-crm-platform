package com.upcraft.crm.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.MvcResult;

import tools.jackson.databind.JsonNode;

import com.upcraft.crm.inquiry.support.AbstractInquiryIntegrationTest;

/**
 * IQ-8: an inquiry holds personal data of a person who is not a user of the product. Creating, changing, assigning and
 * closing one, and a refused request, must leave the requester's name, email, phone and message out of every log line,
 * every audit entry and every error answer.
 */
@ExtendWith(OutputCaptureExtension.class)
class InquiryLoggingTest extends AbstractInquiryIntegrationTest {

    private static final String NAME = "Zebulon Quixote";
    private static final String EMAIL = "zebulon.quixote@privacy-check.example.test";
    private static final String PHONE = "+99 555 010 0199";
    private static final String MESSAGE = "Allergic to marigolds and meetings";

    // The whole life of an inquiry leaves no personal value in logs, audit entries or error answers.
    @Test
    void inquiryLifecycle_whenLoggedAndAudited_leaksNoPersonalData(CapturedOutput capturedOutput) throws Exception {
        Workspace workspace = createSeededWorkspace("Inquiry Privacy Workspace");
        String bearer = workspace.adminBearer();
        Map<String, Object> fields = inquiryFields(workspace.tenantId());
        fields.put("requesterName", NAME);
        fields.put("requesterEmail", EMAIL);
        fields.put("requesterPhone", PHONE);
        fields.put("message", MESSAGE);
        JsonNode createdInquiry = createInquiry(bearer, fields);
        UUID inquiryId = idOf(createdInquiry);
        send(patchRequest(inquiryUrl(inquiryId, "")), bearer,
                json(updateInquiryFields(createdInquiry, null, "Privacy Co"))).andExpect(status().isOk());
        assignInquiry(bearer, inquiryId, newMemberUserId(workspace.tenantId()));
        Map<String, Object> badEmailFields = new LinkedHashMap<>(fields);
        badEmailFields.put("requesterEmail", "not an email " + PHONE + " " + NAME);
        Map<String, Object> badBusinessFields = new LinkedHashMap<>(fields);
        badBusinessFields.put("businessId", UUID.randomUUID().toString());
        MvcResult refusedByValidation = send(post(INQUIRIES_URL), bearer, json(badEmailFields))
                .andExpect(status().isBadRequest()).andReturn();
        MvcResult refusedByBusiness = send(post(INQUIRIES_URL), bearer, json(badBusinessFields))
                .andExpect(status().isBadRequest()).andReturn();
        send(post(inquiryUrl(inquiryId, "close")), bearer, json(Map.of("reason", "Not relevant", "version",
                readBody(send(getRequest(inquiryUrl(inquiryId, "")), bearer, null).andReturn()).get("version")
                        .asLong()))).andExpect(status().isOk());

        assertThat(capturedOutput.getAll()).doesNotContain("Zebulon", "privacy-check.example.test", "555 010 0199",
                "marigolds");
        assertThat(refusedByValidation.getResponse().getContentAsString()).doesNotContain("Zebulon", "555 010 0199");
        assertThat(refusedByBusiness.getResponse().getContentAsString()).doesNotContain("Zebulon",
                "privacy-check.example.test", "555 010 0199", "marigolds");
        String auditText = readSuperuserString("select coalesce(string_agg(changes::text || action || "
                + "coalesce(entity_id::text, ''), ' '), '') from audit_log where tenant_id = ?", workspace.tenantId());
        assertThat(auditText).contains("INQUIRY_CREATED", "INQUIRY_UPDATED", "INQUIRY_ASSIGNED",
                "INQUIRY_CLOSED").doesNotContain("Zebulon", "privacy-check", "555", "marigolds");
        String historyText = readSuperuserString("select coalesce(string_agg(summary, ' '), '') "
                + "from history_event where parent_id = ?", inquiryId);
        assertThat(historyText).doesNotContain("Zebulon", "privacy-check", "555", "marigolds");
    }
}
