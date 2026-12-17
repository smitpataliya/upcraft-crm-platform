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
 * IQ-5: an inquiry may belong to one active business of the same workspace. Another workspace's, an unknown, a deleted
 * or a deactivated business is refused with 400 and takes no inquiry number. A business can be linked or removed later
 * and each change leaves a history line.
 */
class InquiryBusinessLinkTest extends AbstractInquiryIntegrationTest {

    // A business of the same workspace is linked and its name is shown.
    @Test
    void createInquiry_withAnActiveBusiness_linksItAndShowsItsName() throws Exception {
        Workspace workspace = createSeededWorkspace("Link Own Workspace");
        UUID businessId = idOf(createBusiness(workspace.adminBearer(), "Linked Trading Co"));
        Map<String, Object> fields = inquiryFields(workspace.tenantId());
        fields.put("businessId", businessId.toString());

        JsonNode createdInquiry = createInquiry(workspace.adminBearer(), fields);

        assertThat(createdInquiry.get("businessId").asString()).isEqualTo(businessId.toString());
        assertThat(createdInquiry.get("businessName").asString()).isEqualTo("Linked Trading Co");
    }

    // Another workspace's, an unknown, a deleted and a deactivated business all get 400 and take no number.
    @Test
    void createInquiry_withAnUnusableBusiness_answers400AndTakesNoNumber() throws Exception {
        Workspace workspace = createSeededWorkspace("Link Refused Workspace");
        Workspace otherWorkspace = createSeededWorkspace("Link Other Workspace");
        UUID foreignBusinessId = idOf(createBusiness(otherWorkspace.adminBearer(), "Foreign Co"));
        UUID deletedBusinessId = idOf(createBusiness(workspace.adminBearer(), "Deleted Co"));
        send(deleteRequest(BUSINESSES_URL + "/" + deletedBusinessId), workspace.adminBearer(), null)
                .andExpect(status().isNoContent());
        UUID inactiveBusinessId = idOf(createBusiness(workspace.adminBearer(), "Inactive Co"));
        send(post(BUSINESSES_URL + "/" + inactiveBusinessId + "/deactivate"), workspace.adminBearer(), null)
                .andExpect(status().isOk());

        for (UUID unusableBusinessId : new UUID[] {foreignBusinessId, UUID.randomUUID(), deletedBusinessId,
                inactiveBusinessId}) {
            Map<String, Object> fields = inquiryFields(workspace.tenantId());
            fields.put("businessId", unusableBusinessId.toString());
            send(post(INQUIRIES_URL), workspace.adminBearer(), json(fields)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INQUIRY_BUSINESS_INVALID"));
        }

        assertThat(countStoredInquiries(workspace.tenantId())).isZero();
        assertThat(newInquiry(workspace).get("number").asString()).isEqualTo("INQ-000001");
    }

    // Linking later writes a history line and shows the name; unlinking writes another and clears it.
    @Test
    void updateInquiry_linkingAndUnlinkingABusiness_writesHistoryLines() throws Exception {
        Workspace workspace = createSeededWorkspace("Link Later Workspace");
        UUID businessId = idOf(createBusiness(workspace.adminBearer(), "Later Co"));
        JsonNode createdInquiry = newInquiry(workspace);
        UUID inquiryId = idOf(createdInquiry);

        JsonNode linkedInquiry = readBody(send(patchRequest(inquiryUrl(inquiryId, "")), workspace.adminBearer(),
                json(updateInquiryFields(createdInquiry, businessId, null))).andExpect(status().isOk()).andReturn());
        assertThat(linkedInquiry.get("businessName").asString()).isEqualTo("Later Co");
        assertThat(storedEventTypes(inquiryId)).isEqualTo("INQUIRY_CREATED,INQUIRY_BUSINESS_LINKED");

        JsonNode unlinkedInquiry = readBody(send(patchRequest(inquiryUrl(inquiryId, "")), workspace.adminBearer(),
                json(updateInquiryFields(linkedInquiry, null, null))).andExpect(status().isOk()).andReturn());
        assertThat(unlinkedInquiry.get("businessId").isNull()).isTrue();
        assertThat(unlinkedInquiry.get("businessName").isNull()).isTrue();
        assertThat(storedEventTypes(inquiryId))
                .isEqualTo("INQUIRY_CREATED,INQUIRY_BUSINESS_LINKED,INQUIRY_BUSINESS_UNLINKED");
    }

    // A linked business that is deactivated later still shows on the old inquiry; a new link to it is refused.
    @Test
    void linkedBusiness_deactivatedLater_staysOnTheInquiryButCannotBeLinkedAgain() throws Exception {
        Workspace workspace = createSeededWorkspace("Link Deactivated Later Workspace");
        UUID businessId = idOf(createBusiness(workspace.adminBearer(), "Soon Inactive Co"));
        Map<String, Object> fields = inquiryFields(workspace.tenantId());
        fields.put("businessId", businessId.toString());
        JsonNode linkedInquiry = createInquiry(workspace.adminBearer(), fields);
        JsonNode otherInquiry = newInquiry(workspace);
        send(post(BUSINESSES_URL + "/" + businessId + "/deactivate"), workspace.adminBearer(), null)
                .andExpect(status().isOk());

        JsonNode storedInquiry = readBody(send(getRequest(inquiryUrl(idOf(linkedInquiry), "")),
                workspace.adminBearer(), null).andExpect(status().isOk()).andReturn());
        assertThat(storedInquiry.get("businessName").asString()).isEqualTo("Soon Inactive Co");
        send(patchRequest(inquiryUrl(idOf(otherInquiry), "")), workspace.adminBearer(),
                json(updateInquiryFields(otherInquiry, businessId, null))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INQUIRY_BUSINESS_INVALID"));
    }
}
