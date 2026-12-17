package com.upcraft.crm.engagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.upcraft.crm.engagement.support.AbstractEngagementIntegrationTest;

/**
 * EN-8 (the part the engine owns): the page that guards a parent decides who may read and who may write its notes,
 * assignments and timeline. A role with Read only can read and gets 403 on a change; a role with nothing on the page
 * gets 403 on everything, even with Write on another page; no sign-in gets 401.
 */
class EngagementAccessTest extends AbstractEngagementIntegrationTest {

    private static final String OTHER_PAGE = "LEADS";

    // A role with Read only reads notes, assignments and the timeline, and cannot add a note or an assignment.
    @Test
    void readOnlyRole_canReadButNotWrite() throws Exception {
        Workspace workspace = createWorkspace("Read Only Workspace");
        UUID parentId = newParent(workspace);
        String readOnlyBearer = memberBearer(workspace.tenantId(), grant(GUARDING_PAGE, true, false));
        String assignmentBody = json(Map.of("assigneeUserId", newMemberUserId(workspace.tenantId()).toString()));

        send(getRequest(engagementUrl(parentId, "notes")), readOnlyBearer, null).andExpect(status().isOk());
        send(getRequest(engagementUrl(parentId, "assignments")), readOnlyBearer, null).andExpect(status().isOk());
        send(getRequest(engagementUrl(parentId, "timeline")), readOnlyBearer, null).andExpect(status().isOk());
        send(post(engagementUrl(parentId, "notes")), readOnlyBearer, json(Map.of("body", "x")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        send(post(engagementUrl(parentId, "assignments")), readOnlyBearer, assignmentBody)
                .andExpect(status().isForbidden());
        send(deleteRequest(engagementUrl(parentId, "assignments") + "/" + UUID.randomUUID()), readOnlyBearer, null)
                .andExpect(status().isForbidden());
    }

    // EN-8: for follow-ups and conversations, Read-only reads and gets 403 on a change; no right gets 403 on both.
    @Test
    void followUpsAndConversations_followTheSamePageRules() throws Exception {
        Workspace workspace = createSeededWorkspace("Follow-up Access Workspace");
        UUID parentId = newParent(workspace);
        String readOnlyBearer = memberBearer(workspace.tenantId(), grant(GUARDING_PAGE, true, false));
        String noAccessBearer = memberBearer(workspace.tenantId());
        String followUpBody = json(followUpFields(workspace.tenantId(), Instant.now().plus(Duration.ofDays(1))));
        String communicationBody = json(Map.of("typeItemId",
                itemIdOf(workspace.tenantId(), "COMMUNICATION_TYPE", "CALL").toString(), "direction", "OUTBOUND",
                "subject", "Call", "startedAt", Instant.now().minus(Duration.ofMinutes(1)).toString()));

        send(getRequest(engagementUrl(parentId, "follow-ups")), readOnlyBearer, null).andExpect(status().isOk());
        send(getRequest(engagementUrl(parentId, "communications")), readOnlyBearer, null)
                .andExpect(status().isOk());
        send(post(engagementUrl(parentId, "follow-ups")), readOnlyBearer, followUpBody)
                .andExpect(status().isForbidden());
        send(post(engagementUrl(parentId, "communications")), readOnlyBearer, communicationBody)
                .andExpect(status().isForbidden());
        send(post(followUpActionUrl(parentId, UUID.randomUUID().toString(), "cancel")), readOnlyBearer,
                json(Map.of("version", 0))).andExpect(status().isForbidden());
        send(getRequest(engagementUrl(parentId, "follow-ups")), noAccessBearer, null)
                .andExpect(status().isForbidden());
        send(post(engagementUrl(parentId, "follow-ups")), noAccessBearer, followUpBody)
                .andExpect(status().isForbidden());

        assertThat(countStoredRows("follow_up", parentId)).isZero();
    }

    // A role with Write on the page can add a note.
    @Test
    void writeRole_canAddANote() throws Exception {
        Workspace workspace = createWorkspace("Write Role Workspace");
        UUID parentId = newParent(workspace);
        String writerBearer = memberBearer(workspace.tenantId(), grant(GUARDING_PAGE, true, true));

        addNote(writerBearer, parentId, "Written by a member with Write");
    }

    // A role with nothing on the guarding page, or Write on a different page only, is refused everywhere.
    @Test
    void roleWithoutTheGuardingPage_isRefusedOnEveryEndpoint() throws Exception {
        Workspace workspace = createWorkspace("No Access Workspace");
        UUID parentId = newParent(workspace);
        String noAccessBearer = memberBearer(workspace.tenantId());
        String otherPageBearer = memberBearer(workspace.tenantId(), grant(OTHER_PAGE, true, true));

        for (String bearer : new String[] {noAccessBearer, otherPageBearer}) {
            send(getRequest(engagementUrl(parentId, "notes")), bearer, null).andExpect(status().isForbidden());
            send(getRequest(engagementUrl(parentId, "timeline")), bearer, null).andExpect(status().isForbidden());
            send(post(engagementUrl(parentId, "notes")), bearer, json(Map.of("body", "x")))
                    .andExpect(status().isForbidden());
        }
    }

    // Without a sign-in every endpoint answers 401.
    @Test
    void withoutSignIn_everyEndpointAnswers401() throws Exception {
        Workspace workspace = createWorkspace("Anonymous Workspace");
        UUID parentId = newParent(workspace);

        mockMvc.perform(get(engagementUrl(parentId, "notes"))).andExpect(status().isUnauthorized());
        mockMvc.perform(get(engagementUrl(parentId, "timeline"))).andExpect(status().isUnauthorized());
    }
}
