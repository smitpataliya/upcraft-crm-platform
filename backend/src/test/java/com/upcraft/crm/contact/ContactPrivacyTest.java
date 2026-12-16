package com.upcraft.crm.contact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.upcraft.crm.business.support.AbstractCrmIntegrationTest;

/**
 * BC-13: a contact is personal data of people who are not users of the product. Creating, changing and deleting one
 * must leave its name, email, phone, LinkedIn address and remarks out of every log line and every audit entry, and
 * refused requests must not echo them back.
 */
@ExtendWith(OutputCaptureExtension.class)
class ContactPrivacyTest extends AbstractCrmIntegrationTest {

    private static final String NAME = "Zebulon Quixote";
    private static final String EMAIL = "zebulon.quixote@privacy-check.example.test";
    private static final String PHONE = "+99 555 010 0199";
    private static final String LINKEDIN = "https://www.linkedin.com/in/zebulon-quixote-privacy";
    private static final String REMARKS = "Allergic to marigolds and meetings";

    // The whole life of a contact leaves no personal value in logs or in the audit log.
    @Test
    void contactLifecycle_whenLoggedAndAudited_leaksNoPersonalData(CapturedOutput capturedOutput) throws Exception {
        Workspace workspace = createWorkspace("Privacy Workspace");
        String bearer = workspace.adminBearer();
        UUID businessId = idOf(createBusiness(bearer, "Privacy Home Co"));
        Map<String, Object> fields = contactFields(businessId, NAME);
        fields.put("email", EMAIL);
        fields.put("phone", PHONE);
        fields.put("linkedinUrl", LINKEDIN);
        fields.put("remarks", REMARKS);
        UUID contactId = idOf(readBody(send(post(CONTACTS_URL), bearer, json(fields)).andReturn()));
        Map<String, Object> edit = new java.util.LinkedHashMap<>(fields);
        edit.remove("businessId");
        edit.put("fullName", NAME + " Jr");
        edit.put("email", "changed." + EMAIL);
        edit.put("active", true);
        edit.put("emailUnsubscribed", false);
        edit.put("version", 0);
        send(patchRequest(CONTACTS_URL + "/" + contactId), bearer, json(edit)).andExpect(status().isOk());
        Map<String, Object> badEdit = new java.util.LinkedHashMap<>(edit);
        badEdit.put("email", "not an email " + PHONE);
        send(patchRequest(CONTACTS_URL + "/" + contactId), bearer, json(badEdit)).andExpect(status().isBadRequest());
        send(deleteRequest(CONTACTS_URL + "/" + contactId), bearer, null).andExpect(status().isNoContent());

        String everythingLogged = capturedOutput.getAll();
        assertThat(everythingLogged).doesNotContain("Zebulon", "privacy-check.example.test", "555 010 0199",
                "zebulon-quixote-privacy", "marigolds");
        String auditText = readSuperuserString("select coalesce(string_agg(changes::text || action || "
                + "coalesce(entity_id::text, ''), ' '), '') from audit_log where tenant_id = ?", workspace.tenantId());
        assertThat(auditText).contains("CONTACT_CREATED", "CONTACT_UPDATED", "CONTACT_DELETED")
                .doesNotContain("Zebulon", "privacy-check", "555", "linkedin", "marigolds");
    }
}
