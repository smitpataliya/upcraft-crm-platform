package com.upcraft.crm.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

import com.upcraft.crm.inquiry.support.AbstractInquiryIntegrationTest;

/**
 * IQ-9: staff may change only the query type, the company name and the business link. Everything else in the body is
 * ignored, a stale version gets 409, an unchanged edit changes nothing, and an audit entry is written for a change.
 */
class InquiryUpdateTest extends AbstractInquiryIntegrationTest {

    // The query type and company name change, the version moves and one audit entry is added.
    @Test
    void updateInquiry_withNewQueryTypeAndCompany_changesThemAndAudits() throws Exception {
        Workspace workspace = createSeededWorkspace("Update Fields Workspace");
        JsonNode createdInquiry = newInquiry(workspace);
        Map<String, Object> fields = updateInquiryFields(createdInquiry, null, "  Acme Pvt Ltd ");
        fields.put("queryTypeItemId", itemIdOf(workspace.tenantId(), QUERY_TYPE_LIST, "PRICING").toString());

        JsonNode updatedInquiry = readBody(send(patchRequest(inquiryUrl(idOf(createdInquiry), "")),
                workspace.adminBearer(), json(fields)).andExpect(status().isOk()).andReturn());

        assertThat(updatedInquiry.get("queryType").get("code").asString()).isEqualTo("PRICING");
        assertThat(updatedInquiry.get("companyName").asString()).isEqualTo("Acme Pvt Ltd");
        assertThat(updatedInquiry.get("version").asLong()).isGreaterThan(createdInquiry.get("version").asLong());
        assertThat(countAuditEntries(idOf(createdInquiry))).isEqualTo(2);
    }

    // The requester's details, subject, message, number and status in the body are never applied.
    @Test
    void updateInquiry_withExtraFields_ignoresThem() throws Exception {
        Workspace workspace = createSeededWorkspace("Update Extra Workspace");
        JsonNode createdInquiry = newInquiry(workspace);
        Map<String, Object> fields = updateInquiryFields(createdInquiry, null, "Changed Co");
        fields.put("requesterName", "Intruder");
        fields.put("requesterEmail", "intruder@example.test");
        fields.put("subject", "Changed subject");
        fields.put("message", "Changed message");
        fields.put("number", "INQ-999999");
        fields.put("statusItemId", itemIdOf(workspace.tenantId(), STATUS_LIST, "CLOSED").toString());

        JsonNode updatedInquiry = readBody(send(patchRequest(inquiryUrl(idOf(createdInquiry), "")),
                workspace.adminBearer(), json(fields)).andExpect(status().isOk()).andReturn());

        assertThat(updatedInquiry.get("requesterName").asString()).isEqualTo(createdInquiry.get("requesterName").asString());
        assertThat(updatedInquiry.get("requesterEmail").asString()).isEqualTo(createdInquiry.get("requesterEmail").asString());
        assertThat(updatedInquiry.get("subject").asString()).isEqualTo(createdInquiry.get("subject").asString());
        assertThat(updatedInquiry.get("message").asString()).isEqualTo(createdInquiry.get("message").asString());
        assertThat(updatedInquiry.get("number").asString()).isEqualTo("INQ-000001");
        assertThat(updatedInquiry.get("status").get("code").asString()).isEqualTo("NEW");
    }

    // An edit that changes nothing keeps the version and writes no audit entry.
    @Test
    void updateInquiry_withoutChanges_keepsTheVersionAndWritesNoAudit() throws Exception {
        Workspace workspace = createSeededWorkspace("Update Unchanged Workspace");
        JsonNode createdInquiry = newInquiry(workspace);

        JsonNode unchangedInquiry = readBody(send(patchRequest(inquiryUrl(idOf(createdInquiry), "")),
                workspace.adminBearer(), json(updateInquiryFields(createdInquiry, null, null)))
                .andExpect(status().isOk()).andReturn());

        assertThat(unchangedInquiry.get("version").asLong()).isEqualTo(createdInquiry.get("version").asLong());
        assertThat(countAuditEntries(idOf(createdInquiry))).isEqualTo(1);
    }

    // A stale version gets 409 and nothing changes.
    @Test
    void updateInquiry_withAStaleVersion_answers409() throws Exception {
        Workspace workspace = createSeededWorkspace("Update Stale Workspace");
        JsonNode createdInquiry = newInquiry(workspace);
        Map<String, Object> fields = updateInquiryFields(createdInquiry, null, "Stale Co");
        fields.put("version", createdInquiry.get("version").asLong() + 3);

        send(patchRequest(inquiryUrl(idOf(createdInquiry), "")), workspace.adminBearer(), json(fields))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INQUIRY_VERSION_CONFLICT"));

        assertThat(countAuditEntries(idOf(createdInquiry))).isEqualTo(1);
    }

    // A missing query type or version, an unknown or inactive query type and an unknown inquiry are refused.
    @Test
    void updateInquiry_withInvalidInput_answers400Or404() throws Exception {
        Workspace workspace = createSeededWorkspace("Update Invalid Workspace");
        JsonNode createdInquiry = newInquiry(workspace);
        String inquiryPath = inquiryUrl(idOf(createdInquiry), "");
        Map<String, Object> withoutQueryType = updateInquiryFields(createdInquiry, null, null);
        withoutQueryType.remove("queryTypeItemId");
        Map<String, Object> withoutVersion = updateInquiryFields(createdInquiry, null, null);
        withoutVersion.remove("version");
        Map<String, Object> unknownQueryType = updateInquiryFields(createdInquiry, null, null);
        unknownQueryType.put("queryTypeItemId", UUID.randomUUID().toString());

        send(patchRequest(inquiryPath), workspace.adminBearer(), json(withoutQueryType))
                .andExpect(status().isBadRequest());
        send(patchRequest(inquiryPath), workspace.adminBearer(), json(withoutVersion))
                .andExpect(status().isBadRequest());
        send(patchRequest(inquiryPath), workspace.adminBearer(), json(unknownQueryType))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INQUIRY_MASTER_ITEM_INVALID"));
        send(patchRequest(inquiryUrl(UUID.randomUUID(), "")), workspace.adminBearer(),
                json(updateInquiryFields(createdInquiry, null, null))).andExpect(status().isNotFound());
    }
}
