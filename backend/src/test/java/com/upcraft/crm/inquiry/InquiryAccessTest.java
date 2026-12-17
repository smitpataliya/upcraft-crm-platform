package com.upcraft.crm.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.JsonNode;

import com.upcraft.crm.inquiry.support.AbstractInquiryIntegrationTest;

/**
 * IQ-6: the Inquiries page decides who may read and who may change inquiries. Read-only reads and gets 403 on every
 * change; a role with nothing on the page, or Write on another page only, gets 403 everywhere; no sign-in gets 401.
 * Write requests carry valid bodies because argument validation runs before the page check.
 */
class InquiryAccessTest extends AbstractInquiryIntegrationTest {

    private static final String OTHER_PAGE = "LEADS";

    // Read-only lists and reads, and is refused on create, edit, status, assign and close.
    @Test
    void readOnlyRole_canReadButNotChange() throws Exception {
        Workspace workspace = createSeededWorkspace("Inquiry Read Only Workspace");
        JsonNode createdInquiry = newInquiry(workspace);
        UUID inquiryId = idOf(createdInquiry);
        String readOnlyBearer = memberBearer(workspace.tenantId(), grant(INQUIRIES_PAGE, true, false));

        send(getRequest(INQUIRIES_URL), readOnlyBearer, null).andExpect(status().isOk());
        send(getRequest(INQUIRIES_URL + "/summary"), readOnlyBearer, null).andExpect(status().isOk());
        send(getRequest(inquiryUrl(inquiryId, "")), readOnlyBearer, null).andExpect(status().isOk());
        send(post(INQUIRIES_URL), readOnlyBearer, json(inquiryFields(workspace.tenantId())))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        send(patchRequest(inquiryUrl(inquiryId, "")), readOnlyBearer,
                json(updateInquiryFields(createdInquiry, null, "Changed"))).andExpect(status().isForbidden());
        send(post(inquiryUrl(inquiryId, "status")), readOnlyBearer, json(Map.of("statusItemId",
                itemIdOf(workspace.tenantId(), STATUS_LIST, "IN_PROGRESS").toString(), "version", 0)))
                .andExpect(status().isForbidden());
        send(post(inquiryUrl(inquiryId, "assign")), readOnlyBearer,
                json(Map.of("assigneeUserId", newMemberUserId(workspace.tenantId()).toString())))
                .andExpect(status().isForbidden());
        send(post(inquiryUrl(inquiryId, "close")), readOnlyBearer, json(Map.of("reason", "x", "version", 0)))
                .andExpect(status().isForbidden());

        assertThat(countStoredInquiries(workspace.tenantId())).isEqualTo(1);
        assertThat(storedEventTypes(inquiryId)).isEqualTo("INQUIRY_CREATED");
    }

    // A role with Write on the page can create an inquiry.
    @Test
    void writeRole_canCreateAnInquiry() throws Exception {
        Workspace workspace = createSeededWorkspace("Inquiry Write Workspace");
        String writerBearer = memberBearer(workspace.tenantId(), grant(INQUIRIES_PAGE, true, true));

        createInquiry(writerBearer, inquiryFields(workspace.tenantId()));
    }

    // A role with nothing on the page, or rights on another page only, is refused on reads and writes.
    @Test
    void roleWithoutTheInquiriesPage_isRefusedEverywhere() throws Exception {
        Workspace workspace = createSeededWorkspace("Inquiry No Access Workspace");
        UUID inquiryId = idOf(newInquiry(workspace));
        String noAccessBearer = memberBearer(workspace.tenantId());
        String otherPageBearer = memberBearer(workspace.tenantId(), grant(OTHER_PAGE, true, true));

        for (String bearer : new String[] {noAccessBearer, otherPageBearer}) {
            send(getRequest(INQUIRIES_URL), bearer, null).andExpect(status().isForbidden());
            send(getRequest(INQUIRIES_URL + "/summary"), bearer, null).andExpect(status().isForbidden());
            send(getRequest(inquiryUrl(inquiryId, "")), bearer, null).andExpect(status().isForbidden());
            send(post(INQUIRIES_URL), bearer, json(inquiryFields(workspace.tenantId())))
                    .andExpect(status().isForbidden());
        }

        assertThat(countStoredInquiries(workspace.tenantId())).isEqualTo(1);
    }

    // Without a sign-in every inquiry endpoint answers 401.
    @Test
    void withoutSignIn_everyEndpointAnswers401() throws Exception {
        UUID inquiryId = UUID.randomUUID();

        mockMvc.perform(get(INQUIRIES_URL)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(INQUIRIES_URL + "/summary")).andExpect(status().isUnauthorized());
        mockMvc.perform(get(inquiryUrl(inquiryId, ""))).andExpect(status().isUnauthorized());
        mockMvc.perform(post(INQUIRIES_URL)).andExpect(status().isUnauthorized());
        mockMvc.perform(post(inquiryUrl(inquiryId, "close"))).andExpect(status().isUnauthorized());
    }
}
