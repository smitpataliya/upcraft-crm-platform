package com.upcraft.crm.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

import com.upcraft.crm.inquiry.support.AbstractInquiryIntegrationTest;

/**
 * IQ-13: a status or query type that an inquiry uses cannot be deleted (409 MASTER_ITEM_IN_USE). Once deactivated it
 * stays on the inquiries that already have it but cannot be chosen again.
 */
class InquiryMasterUsageTest extends AbstractInquiryIntegrationTest {

    // A status an inquiry uses is refused on delete; after the inquiry moves on, it can be deleted.
    @Test
    void deleteStatus_whenAnInquiryUsesIt_isRefusedUntilFree() throws Exception {
        Workspace workspace = createSeededWorkspace("Status In Use Workspace");
        UUID waitingStatusId = createStatus(workspace, "Waiting for customer", "ACTIVE");
        JsonNode createdInquiry = newInquiry(workspace);
        UUID inquiryId = idOf(createdInquiry);
        JsonNode waitingInquiry = readBody(send(post(inquiryUrl(inquiryId, "status")), workspace.adminBearer(),
                json(Map.of("statusItemId", waitingStatusId.toString(), "version",
                        createdInquiry.get("version").asLong()))).andExpect(status().isOk()).andReturn());

        send(deleteRequest(itemsUrl(STATUS_LIST) + "/" + waitingStatusId), workspace.adminBearer(), null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MASTER_ITEM_IN_USE"));

        send(post(inquiryUrl(inquiryId, "status")), workspace.adminBearer(), json(Map.of("statusItemId",
                itemIdOf(workspace.tenantId(), STATUS_LIST, "IN_PROGRESS").toString(), "version",
                waitingInquiry.get("version").asLong()))).andExpect(status().isOk());
        send(deleteRequest(itemsUrl(STATUS_LIST) + "/" + waitingStatusId), workspace.adminBearer(), null)
                .andExpect(status().isNoContent());
    }

    // A deactivated status stays on its inquiries and cannot be chosen again.
    @Test
    void deactivatedStatus_staysOnOldInquiriesButIsRefusedForNewMoves() throws Exception {
        Workspace workspace = createSeededWorkspace("Status Deactivated Workspace");
        UUID waitingStatusId = createStatus(workspace, "Waiting for customer", "ACTIVE");
        JsonNode firstInquiry = newInquiry(workspace);
        JsonNode secondInquiry = newInquiry(workspace);
        send(post(inquiryUrl(idOf(firstInquiry), "status")), workspace.adminBearer(), json(Map.of("statusItemId",
                waitingStatusId.toString(), "version", firstInquiry.get("version").asLong())))
                .andExpect(status().isOk());
        send(post(itemsUrl(STATUS_LIST) + "/" + waitingStatusId + "/deactivate"), workspace.adminBearer(), null)
                .andExpect(status().isOk());

        JsonNode storedInquiry = readBody(send(getRequest(inquiryUrl(idOf(firstInquiry), "")),
                workspace.adminBearer(), null).andExpect(status().isOk()).andReturn());
        assertThat(storedInquiry.get("status").get("label").asString()).isEqualTo("Waiting for customer");
        send(post(inquiryUrl(idOf(secondInquiry), "status")), workspace.adminBearer(), json(Map.of("statusItemId",
                waitingStatusId.toString(), "version", secondInquiry.get("version").asLong())))
                .andExpect(status().isBadRequest());
    }

    // A query type an inquiry uses is refused on delete.
    @Test
    void deleteQueryType_whenAnInquiryUsesIt_isRefused() throws Exception {
        Workspace workspace = createSeededWorkspace("Query Type In Use Workspace");
        UUID customTypeId = idOf(createQueryType(workspace.adminBearer(), "Partnership talk"));
        Map<String, Object> fields = inquiryFields(workspace.tenantId());
        fields.put("queryTypeItemId", customTypeId.toString());
        createInquiry(workspace.adminBearer(), fields);

        send(deleteRequest(itemsUrl(QUERY_TYPE_LIST) + "/" + customTypeId), workspace.adminBearer(), null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MASTER_ITEM_IN_USE"));
    }

    // A deactivated query type stays on its inquiry (which can still be edited) and is refused for new ones.
    @Test
    void deactivatedQueryType_staysOnOldInquiriesButIsRefusedForNewOnes() throws Exception {
        Workspace workspace = createSeededWorkspace("Query Type Deactivated Workspace");
        UUID customTypeId = idOf(createQueryType(workspace.adminBearer(), "Retired topic"));
        Map<String, Object> fields = inquiryFields(workspace.tenantId());
        fields.put("queryTypeItemId", customTypeId.toString());
        JsonNode oldInquiry = createInquiry(workspace.adminBearer(), fields);
        send(post(itemsUrl(QUERY_TYPE_LIST) + "/" + customTypeId + "/deactivate"), workspace.adminBearer(), null)
                .andExpect(status().isOk());

        send(post(INQUIRIES_URL), workspace.adminBearer(), json(fields)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INQUIRY_MASTER_ITEM_INVALID"));
        JsonNode editedInquiry = readBody(send(patchRequest(inquiryUrl(idOf(oldInquiry), "")),
                workspace.adminBearer(), json(updateInquiryFields(oldInquiry, null, "Still editable")))
                .andExpect(status().isOk()).andReturn());
        assertThat(editedInquiry.get("queryType").get("label").asString()).isEqualTo("Retired topic");
        assertThat(countStoredInquiries(workspace.tenantId())).isEqualTo(1);
    }
}
