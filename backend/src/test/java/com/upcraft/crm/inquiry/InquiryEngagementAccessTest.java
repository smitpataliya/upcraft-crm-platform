package com.upcraft.crm.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.upcraft.crm.inquiry.support.AbstractInquiryIntegrationTest;

/**
 * IQ-10: the Inquiries page also guards the notes, assignments, follow-ups, conversations and timeline of an inquiry.
 * Read-only reads and gets 403 on every change; no right on the page gets 403 everywhere; no sign-in gets 401. Write
 * requests carry valid bodies because argument validation runs before the page check.
 */
class InquiryEngagementAccessTest extends AbstractInquiryIntegrationTest {

    private static final String OTHER_PAGE = "LEADS";

    // Read-only reads all five areas and is refused on every change.
    @Test
    void readOnlyRole_canReadButNotChangeTheEngagement() throws Exception {
        Workspace workspace = createSeededWorkspace("Inquiry Engagement Read Only");
        UUID inquiryId = idOf(newInquiry(workspace));
        String readOnlyBearer = memberBearer(workspace.tenantId(), grant(INQUIRIES_PAGE, true, false));

        for (String areaName : new String[] {"notes", "assignments", "follow-ups", "communications", "timeline"}) {
            send(getRequest(inquiryUrl(inquiryId, areaName)), readOnlyBearer, null).andExpect(status().isOk());
        }
        send(post(inquiryUrl(inquiryId, "notes")), readOnlyBearer, json(Map.of("body", "x")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        send(post(inquiryUrl(inquiryId, "follow-ups")), readOnlyBearer, json(followUpFields(workspace.tenantId())))
                .andExpect(status().isForbidden());
        send(post(inquiryUrl(inquiryId, "communications")), readOnlyBearer,
                json(communicationFields(workspace.tenantId()))).andExpect(status().isForbidden());
        send(deleteRequest(inquiryUrl(inquiryId, "assignments") + "/" + UUID.randomUUID()), readOnlyBearer, null)
                .andExpect(status().isForbidden());

        assertThat(countStoredRows("note", inquiryId)).isZero();
        assertThat(countStoredRows("follow_up", inquiryId)).isZero();
        assertThat(countStoredRows("communication_log", inquiryId)).isZero();
    }

    // A role with Write on the page can add a note, a follow-up and a conversation.
    @Test
    void writeRole_canAddNotesFollowUpsAndConversations() throws Exception {
        Workspace workspace = createSeededWorkspace("Inquiry Engagement Writer");
        UUID inquiryId = idOf(newInquiry(workspace));
        String writerBearer = memberBearer(workspace.tenantId(), grant(INQUIRIES_PAGE, true, true));

        send(post(inquiryUrl(inquiryId, "notes")), writerBearer, json(Map.of("body", "Called back")))
                .andExpect(status().isCreated());
        send(post(inquiryUrl(inquiryId, "follow-ups")), writerBearer, json(followUpFields(workspace.tenantId())))
                .andExpect(status().isCreated());
        send(post(inquiryUrl(inquiryId, "communications")), writerBearer,
                json(communicationFields(workspace.tenantId()))).andExpect(status().isCreated());
    }

    // No right on the page, or Write on another page only, is refused on reads and writes.
    @Test
    void roleWithoutTheInquiriesPage_isRefusedOnEveryEngagementEndpoint() throws Exception {
        Workspace workspace = createSeededWorkspace("Inquiry Engagement No Access");
        UUID inquiryId = idOf(newInquiry(workspace));
        String noAccessBearer = memberBearer(workspace.tenantId());
        String otherPageBearer = memberBearer(workspace.tenantId(), grant(OTHER_PAGE, true, true));

        for (String bearer : new String[] {noAccessBearer, otherPageBearer}) {
            send(getRequest(inquiryUrl(inquiryId, "notes")), bearer, null).andExpect(status().isForbidden());
            send(getRequest(inquiryUrl(inquiryId, "timeline")), bearer, null).andExpect(status().isForbidden());
            send(post(inquiryUrl(inquiryId, "notes")), bearer, json(Map.of("body", "x")))
                    .andExpect(status().isForbidden());
        }
    }

    // Without a sign-in every engagement endpoint answers 401.
    @Test
    void withoutSignIn_everyEngagementEndpointAnswers401() throws Exception {
        UUID inquiryId = UUID.randomUUID();

        mockMvc.perform(get(inquiryUrl(inquiryId, "notes"))).andExpect(status().isUnauthorized());
        mockMvc.perform(get(inquiryUrl(inquiryId, "timeline"))).andExpect(status().isUnauthorized());
        mockMvc.perform(post(inquiryUrl(inquiryId, "follow-ups"))).andExpect(status().isUnauthorized());
    }
}
