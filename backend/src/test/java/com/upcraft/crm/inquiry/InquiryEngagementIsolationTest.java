package com.upcraft.crm.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.upcraft.crm.inquiry.support.AbstractInquiryIntegrationTest;

/**
 * IQ-11: the notes, assignments, follow-ups, conversations and timeline of an inquiry are invisible to another
 * workspace, on reads and on writes, and nothing is stored for the other workspace's attempts.
 */
class InquiryEngagementIsolationTest extends AbstractInquiryIntegrationTest {

    // Another workspace gets 404 on every engagement endpoint of an inquiry it does not own.
    @Test
    void otherWorkspace_cannotReadOrWriteTheEngagementOfAnInquiry() throws Exception {
        Workspace ownerWorkspace = createSeededWorkspace("Inquiry Engagement Owner");
        Workspace otherWorkspace = createSeededWorkspace("Inquiry Engagement Other");
        UUID inquiryId = idOf(newInquiry(ownerWorkspace));
        send(post(inquiryUrl(inquiryId, "notes")), ownerWorkspace.adminBearer(), json(Map.of("body", "Private")))
                .andExpect(status().isCreated());
        String otherBearer = otherWorkspace.adminBearer();

        for (String areaName : new String[] {"notes", "assignments", "follow-ups", "communications", "timeline"}) {
            send(getRequest(inquiryUrl(inquiryId, areaName)), otherBearer, null).andExpect(status().isNotFound());
        }
        send(post(inquiryUrl(inquiryId, "notes")), otherBearer, json(Map.of("body", "Intrusion")))
                .andExpect(status().isNotFound());
        send(post(inquiryUrl(inquiryId, "follow-ups")), otherBearer, json(followUpFields(otherWorkspace.tenantId())))
                .andExpect(status().isNotFound());
        send(post(inquiryUrl(inquiryId, "communications")), otherBearer,
                json(communicationFields(otherWorkspace.tenantId()))).andExpect(status().isNotFound());
        send(deleteRequest(inquiryUrl(inquiryId, "assignments") + "/" + UUID.randomUUID()), otherBearer, null)
                .andExpect(status().isNotFound());

        assertThat(countStoredRows("note", inquiryId)).isEqualTo(1);
        assertThat(countStoredRows("follow_up", inquiryId)).isZero();
        assertThat(countStoredRows("communication_log", inquiryId)).isZero();
        assertThat(storedEventTypes(inquiryId)).isEqualTo("INQUIRY_CREATED,NOTE_ADDED");
    }
}
