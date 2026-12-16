package com.upcraft.crm.contact;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.business.support.AbstractCrmIntegrationTest;

/**
 * BC-8, BC-9, BC-10, BC-11 and BC-12 for contacts: create, read, edit, delete, validation, listing and the rules that
 * tie a contact to its business.
 */
class ContactEndpointsTest extends AbstractCrmIntegrationTest {

    // BC-12: a contact is created, trimmed, its email stored in lower case, its traits ordered and without repeats.
    @Test
    void create_whenInputIsValid_storesCleanedFieldsAndAnswersWithTheBusinessName() throws Exception {
        Workspace workspace = createWorkspace("Create Contact Workspace");
        String bearer = workspace.adminBearer();
        UUID businessId = idOf(createBusiness(bearer, "Contact Home Co"));
        Map<String, Object> fields = contactFields(businessId, "  Dana Doe ");
        fields.put("email", "Dana.Doe@Example.Test");
        fields.put("phone", " +91 99999 00000 ");
        fields.put("linkedinUrl", "https://www.linkedin.com/in/dana");
        fields.put("remarks", "Prefers mornings.\nCalls back late.");
        fields.put("workingHoursStart", "09:00");
        fields.put("workingHoursEnd", "17:30");
        fields.put("traits", List.of("RISK_TAKER", "ANALYTICAL", "RISK_TAKER"));
        fields.put("emailUnsubscribed", true);

        JsonNode created = readBody(send(post(CONTACTS_URL), bearer, json(fields))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fullName").value("Dana Doe"))
                .andExpect(jsonPath("$.email").value("dana.doe@example.test"))
                .andExpect(jsonPath("$.phone").value("+91 99999 00000"))
                .andExpect(jsonPath("$.businessId").value(businessId.toString()))
                .andExpect(jsonPath("$.businessName").value("Contact Home Co"))
                .andExpect(jsonPath("$.workingHoursStart").value("09:00:00"))
                .andExpect(jsonPath("$.workingHoursEnd").value("17:30:00"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.emailUnsubscribed").value(true))
                .andExpect(jsonPath("$.traits.length()").value(2))
                .andExpect(jsonPath("$.traits[0]").value("ANALYTICAL"))
                .andExpect(jsonPath("$.traits[1]").value("RISK_TAKER"))
                .andExpect(jsonPath("$.tenantId").doesNotExist())
                .andReturn());

        assertThat(readSuperuserString("select tenant_id::text from contact where id = ?::uuid",
                created.get("id").asString())).isEqualTo(workspace.tenantId().toString());
        assertThat(readSuperuserString("select count(*) from audit_log where entity_id = ?::uuid "
                + "and action = 'CONTACT_CREATED'", created.get("id").asString())).isEqualTo("1");
    }

    // Fields the request has no place for (tenant, id, state, version) are never bound to anything.
    @Test
    void create_whenBodyHasExtraFields_ignoresThemAndUsesTheCallersWorkspace() throws Exception {
        Workspace workspace = createWorkspace("Extra Contact Workspace");
        Workspace other = createWorkspace("Extra Contact Other");
        UUID businessId = idOf(createBusiness(workspace.adminBearer(), "Extra Home Co"));
        UUID chosenId = UUID.randomUUID();
        Map<String, Object> fields = contactFields(businessId, "Extra Person");
        fields.put("tenantId", other.tenantId().toString());
        fields.put("id", chosenId.toString());
        fields.put("version", 9);
        fields.put("status", 9);

        UUID contactId = idOf(readBody(send(post(CONTACTS_URL), workspace.adminBearer(), json(fields))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.version").value(0)).andReturn()));

        assertThat(contactId).isNotEqualTo(chosenId);
        assertThat(readSuperuserString("select tenant_id::text from contact where id = ?", contactId))
                .isEqualTo(workspace.tenantId().toString());
    }

    // BC-9: every kind of bad input is a 400 with nothing stored.
    @Test
    void create_whenInputIsInvalid_isRefusedAndStoresNothing() throws Exception {
        Workspace workspace = createWorkspace("Invalid Contact Workspace");
        String bearer = workspace.adminBearer();
        UUID businessId = idOf(createBusiness(bearer, "Invalid Home Co"));
        List<Map<String, Object>> badBodies = List.of(
                contactFields(null, "No Business"),
                with(contactFields(businessId, "   "), "fullName", "   "),
                with(contactFields(businessId, "Long Name"), "fullName", "x".repeat(201)),
                with(contactFields(businessId, "No Title"), "title", ""),
                with(contactFields(businessId, "No Duty"), "responsibility", null),
                with(contactFields(businessId, "Bad Email"), "email", "nope"),
                with(contactFields(businessId, "Js Link"), "linkedinUrl", "javascript:alert(1)"),
                with(contactFields(businessId, "Data Link"), "linkedinUrl", "data:text/html,hi"),
                with(contactFields(businessId, "User Info Link"), "linkedinUrl",
                        "https://user:secret@www.linkedin.com/in/someone"),
                with(contactFields(businessId, "Long Remarks"), "remarks", "x".repeat(2001)),
                with(contactFields(businessId, "Control Name"), "fullName", "Dana\tDoe"),
                with(contactFields(businessId, "Unknown Trait"), "traits", List.of("TELEPATHIC")),
                with(with(contactFields(businessId, "Only Start"), "workingHoursStart", "09:00"),
                        "workingHoursEnd", null),
                with(with(contactFields(businessId, "Backwards"), "workingHoursStart", "17:00"),
                        "workingHoursEnd", "09:00"),
                with(with(contactFields(businessId, "Zero Length"), "workingHoursStart", "09:00"),
                        "workingHoursEnd", "09:00"));

        for (Map<String, Object> badBody : badBodies) {
            send(post(CONTACTS_URL), bearer, json(badBody))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }

        assertThat(readSuperuserString("select count(*) from contact where tenant_id = ?", workspace.tenantId()))
                .isEqualTo("0");
    }

    // BC-8: no contact under an inactive business, and none under a business that does not exist.
    @Test
    void create_whenBusinessIsInactiveOrUnknown_isRefused() throws Exception {
        Workspace workspace = createWorkspace("Inactive Home Workspace");
        String bearer = workspace.adminBearer();
        UUID businessId = idOf(createBusiness(bearer, "Closed Co"));
        UUID existingContactId = idOf(createContact(bearer, businessId, "Already Here"));
        send(post(BUSINESSES_URL + "/" + businessId + "/deactivate"), bearer, null).andExpect(status().isOk());

        send(post(CONTACTS_URL), bearer, json(contactFields(businessId, "Too Late")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BUSINESS_INACTIVE"));
        send(post(CONTACTS_URL), bearer, json(contactFields(UUID.randomUUID(), "Nowhere")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));

        send(getRequest(CONTACTS_URL + "/" + existingContactId), bearer, null).andExpect(status().isOk());
        assertThat(readSuperuserString("select count(*) from contact where business_id = ?", businessId))
                .isEqualTo("1");
    }

    // BC-10 and BC-6: a business id (or tenant id) sent in an edit is never bound, so the contact stays where it
    // is, and a stale edit is refused.
    @Test
    void update_whenBusinessIdSentOrVersionOld_keepsItsBusinessAndRefusesStaleEdits() throws Exception {
        Workspace workspace = createWorkspace("Update Contact Workspace");
        String bearer = workspace.adminBearer();
        UUID homeId = idOf(createBusiness(bearer, "Home Co"));
        UUID otherId = idOf(createBusiness(bearer, "Other Co"));
        UUID contactId = idOf(createContact(bearer, homeId, "Eve Example"));
        String contactUrl = CONTACTS_URL + "/" + contactId;

        Map<String, Object> moveAttempt = updateFields("Eve Example", 0);
        moveAttempt.put("businessId", otherId.toString());
        send(patchRequest(contactUrl), bearer, json(moveAttempt)).andExpect(status().isOk())
                .andExpect(jsonPath("$.businessId").value(homeId.toString()))
                .andExpect(jsonPath("$.version").value(0));
        Map<String, Object> firstEdit = updateFields("Eve Renamed", 0);
        firstEdit.put("email", "EVE@Example.Test");
        firstEdit.put("tenantId", UUID.randomUUID().toString());
        send(patchRequest(contactUrl), bearer, json(firstEdit))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Eve Renamed"))
                .andExpect(jsonPath("$.email").value("eve@example.test"))
                .andExpect(jsonPath("$.businessId").value(homeId.toString()))
                .andExpect(jsonPath("$.version").value(1));
        send(patchRequest(contactUrl), bearer, json(updateFields("Stale Name", 0)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONTACT_VERSION_CONFLICT"));

        send(getRequest(contactUrl), bearer, null).andExpect(jsonPath("$.fullName").value("Eve Renamed"));
        assertThat(readSuperuserString("select business_id::text from contact where id = ?", contactId))
                .isEqualTo(homeId.toString());
    }

    // An edit can deactivate the contact, mark it unsubscribed, change traits and clear optional fields.
    @Test
    void update_whenFlagsTraitsAndOptionalFieldsChange_areStored() throws Exception {
        Workspace workspace = createWorkspace("Flags Workspace");
        String bearer = workspace.adminBearer();
        UUID businessId = idOf(createBusiness(bearer, "Flags Co"));
        Map<String, Object> fields = contactFields(businessId, "Flo Flags");
        fields.put("phone", "12345");
        fields.put("traits", List.of("DECISIVE"));
        UUID contactId = idOf(readBody(send(post(CONTACTS_URL), bearer, json(fields)).andReturn()));

        Map<String, Object> edit = updateFields("Flo Flags", 0);
        edit.put("active", false);
        edit.put("emailUnsubscribed", true);
        edit.put("traits", List.of("COLLABORATIVE", "INNOVATIVE"));
        send(patchRequest(CONTACTS_URL + "/" + contactId), bearer, json(edit))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.emailUnsubscribed").value(true))
                .andExpect(jsonPath("$.phone").doesNotExist())
                .andExpect(jsonPath("$.traits[0]").value("INNOVATIVE"))
                .andExpect(jsonPath("$.traits[1]").value("COLLABORATIVE"));
        assertThat(readSuperuserString("select changes::text from audit_log where entity_id = ?::uuid "
                + "and action = 'CONTACT_UPDATED'", contactId))
                .contains("phone", "active", "emailUnsubscribed", "traits").doesNotContain("12345");
    }

    // BC-11: search, filters, paging and sorting, and the list of one business.
    @Test
    void list_whenFiltered_searchesPagesAndSorts() throws Exception {
        Workspace workspace = createWorkspace("List Contact Workspace");
        String bearer = workspace.adminBearer();
        UUID firstBusiness = idOf(createBusiness(bearer, "First Co"));
        UUID secondBusiness = idOf(createBusiness(bearer, "Second Co"));
        Map<String, Object> ann = contactFields(firstBusiness, "Ann Archer");
        ann.put("email", "ann@one.example.test");
        send(post(CONTACTS_URL), bearer, json(ann)).andExpect(status().isCreated());
        createContact(bearer, firstBusiness, "Bob Baker");
        UUID carolId = idOf(createContact(bearer, secondBusiness, "Carol Cook"));
        Map<String, Object> carolEdit = updateFields("Carol Cook", 0);
        carolEdit.put("emailUnsubscribed", true);
        send(patchRequest(CONTACTS_URL + "/" + carolId), bearer, json(carolEdit)).andExpect(status().isOk());

        send(getRequest(CONTACTS_URL + "?size=2&sortBy=fullName&sortDirection=ASC"), bearer, null)
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].fullName").value("Ann Archer"))
                .andExpect(jsonPath("$.content[1].fullName").value("Bob Baker"));
        send(getRequest(CONTACTS_URL + "?q=ANN@ONE"), bearer, null)
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].fullName").value("Ann Archer"));
        send(getRequest(CONTACTS_URL + "?businessId=" + secondBusiness), bearer, null)
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].businessName").value("Second Co"));
        send(getRequest(CONTACTS_URL + "?emailUnsubscribed=true"), bearer, null)
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].fullName").value("Carol Cook"));
        send(getRequest(CONTACTS_URL + "?sortBy=email"), bearer, null).andExpect(status().isBadRequest());
        send(getRequest(CONTACTS_URL + "?size=101"), bearer, null).andExpect(status().isBadRequest());
        send(getRequest(BUSINESSES_URL + "/" + firstBusiness + "/contacts"), bearer, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].fullName").value("Ann Archer"))
                .andExpect(jsonPath("$[1].fullName").value("Bob Baker"));
    }

    // A deleted contact is gone from every read, soft-deleted in the table, and audited by ids.
    @Test
    void delete_whenContactExists_isSoftDeletedAndHidden() throws Exception {
        Workspace workspace = createWorkspace("Delete Contact Workspace");
        String bearer = workspace.adminBearer();
        UUID businessId = idOf(createBusiness(bearer, "Delete Home Co"));
        UUID contactId = idOf(createContact(bearer, businessId, "Gone Soon"));

        send(deleteRequest(CONTACTS_URL + "/" + contactId), bearer, null).andExpect(status().isNoContent());

        send(getRequest(CONTACTS_URL + "/" + contactId), bearer, null).andExpect(status().isNotFound());
        send(deleteRequest(CONTACTS_URL + "/" + contactId), bearer, null).andExpect(status().isNotFound());
        send(getRequest(CONTACTS_URL), bearer, null).andExpect(jsonPath("$.totalElements").value(0));
        assertThat(readSuperuserString("select status::text || ',' || (deleted_at is not null) from contact "
                + "where id = ?", contactId)).isEqualTo("9,true");
        assertThat(readSuperuserString("select count(*) from audit_log where entity_id = ?::uuid "
                + "and action = 'CONTACT_DELETED'", contactId)).isEqualTo("1");
    }

    // The database itself refuses a trait outside the fixed list and backwards working hours.
    @Test
    void database_whenGivenBadTraitOrHours_refusesTheRow() throws Exception {
        Workspace workspace = createWorkspace("Check Workspace");
        UUID businessId = idOf(createBusiness(workspace.adminBearer(), "Check Co"));

        assertThatSqlIsRefused("insert into contact (id, tenant_id, business_id, full_name, title, responsibility, "
                + "traits) values (?, ?, ?, 'A', 'B', 'C', '{TELEPATHIC}')", workspace.tenantId(), businessId);
        assertThatSqlIsRefused("insert into contact (id, tenant_id, business_id, full_name, title, responsibility, "
                + "working_hours_start, working_hours_end) values (?, ?, ?, 'A', 'B', 'C', '17:00', '09:00')",
                workspace.tenantId(), businessId);
    }

    private void assertThatSqlIsRefused(String sql, UUID tenantId, UUID businessId) {
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> executeSuperuserUpdate(sql, UUID.randomUUID(), tenantId, businessId))
                .hasStackTraceContaining("violates check constraint");
    }

    private Map<String, Object> updateFields(String fullName, long version) {
        Map<String, Object> fields = contactFields(null, fullName);
        fields.put("active", true);
        fields.put("emailUnsubscribed", false);
        fields.put("version", version);
        return fields;
    }

    private Map<String, Object> with(Map<String, Object> fields, String name, Object value) {
        fields.put(name, value);
        return fields;
    }
}
