package com.upcraft.crm.business;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.business.support.AbstractCrmIntegrationTest;

/**
 * BC-1, BC-6, BC-7, BC-9 and BC-11 for businesses: create, read, edit, deactivate, delete, validation, listing.
 * Everything goes through the real sign-in, the real access check and a real PostgreSQL database reached as the
 * non-owner role.
 */
class BusinessEndpointsTest extends AbstractCrmIntegrationTest {

    // BC-1: a valid business is created, trimmed, answered without internal fields, and audited by id only.
    @Test
    void create_whenInputIsValid_storesTrimmedFieldsAndAuditsWithoutValues() throws Exception {
        Workspace workspace = createWorkspace("Create Workspace");
        Map<String, Object> fields = businessFields("  Acme Clinic  ");
        fields.put("website", "https://acme.example.test");
        fields.put("email", "Info@Acme.Example.Test");
        fields.put("city", " Pune ");
        fields.put("phonePrimary", "   ");

        MvcResult created = send(post(BUSINESSES_URL), workspace.adminBearer(), json(fields))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.name").value("Acme Clinic"))
                .andExpect(jsonPath("$.email").value("info@acme.example.test"))
                .andExpect(jsonPath("$.city").value("Pune"))
                .andExpect(jsonPath("$.phonePrimary").doesNotExist())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.tenantId").doesNotExist())
                .andExpect(jsonPath("$.status").doesNotExist())
                .andReturn();

        String businessId = readBody(created).get("id").asString();
        assertThat(readSuperuserString("select tenant_id::text from business where id = ?::uuid", businessId))
                .isEqualTo(workspace.tenantId().toString());
        assertThat(readSuperuserString("select count(*) from audit_log where tenant_id = ? "
                + "and action = 'CRM_BUSINESS_CREATED' and entity_type = 'CRM_BUSINESS' and entity_id = ?::uuid",
                workspace.tenantId(), businessId)).isEqualTo("1");
        assertThat(readSuperuserString("select changes::text from audit_log where entity_id = ?::uuid", businessId))
                .doesNotContain("Acme");
    }

    // BC-9: bad input is a 400 with field errors and nothing is stored.
    @Test
    void create_whenInputIsInvalid_isRefusedAndStoresNothing() throws Exception {
        Workspace workspace = createWorkspace("Invalid Workspace");
        String[] badBodies = {
            json(businessFields("   ")),
            json(businessFields("x".repeat(201))),
            json(withField(businessFields("Bad Email Co"), "email", "not-an-email")),
            json(withField(businessFields("Js Co"), "website", "javascript:alert(1)")),
            json(withField(businessFields("Ftp Co"), "website", "ftp://files.example.test")),
            json(withField(businessFields("No Host Co"), "website", "https://")),
            json(withField(businessFields("User Info Co"), "website", "https://trusted.example.test@evil.example.test")),
            json(withField(businessFields("Control Co"), "city", "Pu\nne")),
            "{}",
            "not json"
        };

        for (String badBody : badBodies) {
            send(post(BUSINESSES_URL), workspace.adminBearer(), badBody)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }

        assertThat(readSuperuserString("select count(*) from business where tenant_id = ?", workspace.tenantId()))
                .isEqualTo("0");
    }

    // Fields the request has no place for (tenant, id, state, version) are never bound to anything.
    @Test
    void create_whenBodyHasExtraFields_ignoresThemAndUsesTheCallersWorkspace() throws Exception {
        Workspace workspace = createWorkspace("Extra Fields Workspace");
        Workspace other = createWorkspace("Extra Fields Other");
        UUID chosenId = UUID.randomUUID();
        Map<String, Object> fields = businessFields("Extra Fields Co");
        fields.put("tenantId", other.tenantId().toString());
        fields.put("id", chosenId.toString());
        fields.put("active", false);
        fields.put("version", 7);
        fields.put("status", 9);

        MvcResult created = send(post(BUSINESSES_URL), workspace.adminBearer(), json(fields))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.version").value(0))
                .andReturn();

        UUID businessId = idOf(readBody(created));
        assertThat(businessId).isNotEqualTo(chosenId);
        assertThat(readSuperuserString("select tenant_id::text from business where id = ?", businessId))
                .isEqualTo(workspace.tenantId().toString());
        assertThat(readSuperuserString("select count(*) from business where tenant_id = ?", other.tenantId()))
                .isEqualTo("0");
    }

    // BC-11: paging, search, filter and sort work; an unknown sort field or a page out of range is a 400.
    @Test
    void list_whenFiltered_pagesSearchesAndSorts() throws Exception {
        Workspace workspace = createWorkspace("List Workspace");
        String bearer = workspace.adminBearer();
        createBusiness(bearer, "Alpha Dental");
        UUID betaId = idOf(createBusiness(bearer, "Beta Dental"));
        createBusiness(bearer, "Gamma 100% Labs");
        send(post(BUSINESSES_URL + "/" + betaId + "/deactivate"), bearer, null).andExpect(status().isOk());

        send(getRequest(BUSINESSES_URL + "?size=2&sortBy=name&sortDirection=asc"), bearer, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.currentPage").value(0))
                .andExpect(jsonPath("$.pageSize").value(2))
                .andExpect(jsonPath("$.content[0].name").value("Alpha Dental"))
                .andExpect(jsonPath("$.content[1].name").value("Beta Dental"));
        send(getRequest(BUSINESSES_URL + "?q=DENTAL&active=true"), bearer, null)
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Alpha Dental"));
        send(getRequest(BUSINESSES_URL).param("q", "100%"), bearer, null)
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].name").value("Gamma 100% Labs"));
        send(getRequest(BUSINESSES_URL).param("q", "%"), bearer, null)
                .andExpect(jsonPath("$.totalElements").value(1));
        send(getRequest(BUSINESSES_URL + "?active=false"), bearer, null)
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].active").value(false));
        send(getRequest(BUSINESSES_URL + "?sortBy=passwordHash"), bearer, null).andExpect(status().isBadRequest());
        send(getRequest(BUSINESSES_URL + "?size=101"), bearer, null).andExpect(status().isBadRequest());
        send(getRequest(BUSINESSES_URL + "?size=0"), bearer, null).andExpect(status().isBadRequest());
        send(getRequest(BUSINESSES_URL + "?page=-1"), bearer, null).andExpect(status().isBadRequest());
        send(getRequest(BUSINESSES_URL + "?sortDirection=sideways"), bearer, null).andExpect(status().isBadRequest());
    }

    // BC-6: an edit made from an old version is refused and the first edit stands; clearing a field works.
    @Test
    void update_whenVersionIsOld_isRefusedAndFirstEditStands() throws Exception {
        Workspace workspace = createWorkspace("Update Workspace");
        String bearer = workspace.adminBearer();
        Map<String, Object> fields = businessFields("Before Co");
        fields.put("city", "Delhi");
        JsonNode created = readBody(send(post(BUSINESSES_URL), bearer, json(fields)).andReturn());
        String businessUrl = BUSINESSES_URL + "/" + idOf(created);

        Map<String, Object> firstEdit = businessFields("After Co");
        firstEdit.put("version", 0);
        send(patchRequest(businessUrl), bearer, json(firstEdit))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("After Co"))
                .andExpect(jsonPath("$.city").doesNotExist())
                .andExpect(jsonPath("$.version").value(1));
        Map<String, Object> staleEdit = businessFields("Stale Co");
        staleEdit.put("version", 0);
        send(patchRequest(businessUrl), bearer, json(staleEdit))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BUSINESS_VERSION_CONFLICT"));
        send(patchRequest(businessUrl), bearer, json(businessFields("No Version Co")))
                .andExpect(status().isBadRequest());

        send(getRequest(businessUrl), bearer, null).andExpect(jsonPath("$.name").value("After Co"));
        assertThat(readSuperuserString("select count(*) from audit_log where entity_id = ?::uuid "
                + "and action = 'CRM_BUSINESS_UPDATED'", idOf(created))).isEqualTo("1");
        assertThat(readSuperuserString("select changes::text from audit_log where entity_id = ?::uuid "
                + "and action = 'CRM_BUSINESS_UPDATED'", idOf(created))).contains("name", "city")
                .doesNotContain("After", "Delhi");
    }

    // An edit that changes nothing neither raises the version nor writes an audit entry.
    @Test
    void update_whenNothingChanges_keepsVersionAndWritesNoAudit() throws Exception {
        Workspace workspace = createWorkspace("Same Workspace");
        String bearer = workspace.adminBearer();
        JsonNode created = createBusiness(bearer, "Same Co");
        Map<String, Object> sameFields = businessFields("Same Co");
        sameFields.put("version", 0);

        send(patchRequest(BUSINESSES_URL + "/" + idOf(created)), bearer, json(sameFields))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));

        assertThat(readSuperuserString("select count(*) from audit_log where entity_id = ?::uuid "
                + "and action = 'CRM_BUSINESS_UPDATED'", idOf(created))).isEqualTo("0");
    }

    // Deactivate and activate are idempotent and audited once per real change.
    @Test
    void deactivateAndActivate_whenRepeated_changeStateOnceEach() throws Exception {
        Workspace workspace = createWorkspace("State Workspace");
        String bearer = workspace.adminBearer();
        UUID businessId = idOf(createBusiness(bearer, "State Co"));
        String businessUrl = BUSINESSES_URL + "/" + businessId;

        send(post(businessUrl + "/deactivate"), bearer, null).andExpect(jsonPath("$.active").value(false));
        send(post(businessUrl + "/deactivate"), bearer, null).andExpect(jsonPath("$.active").value(false));
        send(post(businessUrl + "/activate"), bearer, null).andExpect(jsonPath("$.active").value(true));

        assertThat(readSuperuserString("select count(*) from audit_log where entity_id = ?::uuid "
                + "and action = 'CRM_BUSINESS_DEACTIVATED'", businessId)).isEqualTo("1");
        assertThat(readSuperuserString("select count(*) from audit_log where entity_id = ?::uuid "
                + "and action = 'CRM_BUSINESS_ACTIVATED'", businessId)).isEqualTo("1");
    }

    // BC-7: a business with a contact cannot be deleted; without contacts it is soft-deleted and disappears.
    @Test
    void delete_whenBusinessHasContacts_isRefusedThenSoftDeletedOnceEmpty() throws Exception {
        Workspace workspace = createWorkspace("Delete Workspace");
        String bearer = workspace.adminBearer();
        UUID businessId = idOf(createBusiness(bearer, "Delete Co"));
        UUID contactId = idOf(createContact(bearer, businessId, "Dana Doe"));
        String businessUrl = BUSINESSES_URL + "/" + businessId;

        send(deleteRequest(businessUrl), bearer, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BUSINESS_HAS_CONTACTS"));
        send(getRequest(businessUrl + "/summary"), bearer, null)
                .andExpect(jsonPath("$.contactCount").value(1));
        send(deleteRequest(CONTACTS_URL + "/" + contactId), bearer, null).andExpect(status().isNoContent());
        send(deleteRequest(businessUrl), bearer, null).andExpect(status().isNoContent());

        send(getRequest(businessUrl), bearer, null).andExpect(status().isNotFound());
        send(getRequest(BUSINESSES_URL), bearer, null).andExpect(jsonPath("$.totalElements").value(0));
        assertThat(readSuperuserString("select status::text || ',' || (deleted_at is not null) || ',' "
                + "|| (deleted_by is not null) from business where id = ?", businessId)).isEqualTo("9,true,true");
        assertThat(readSuperuserString("select count(*) from audit_log where entity_id = ?::uuid "
                + "and action = 'CRM_BUSINESS_DELETED'", businessId)).isEqualTo("1");
    }

    // An id that does not exist is 404, not 500.
    @Test
    void get_whenIdIsUnknown_isNotFound() throws Exception {
        Workspace workspace = createWorkspace("Unknown Workspace");

        send(getRequest(BUSINESSES_URL + "/" + UUID.randomUUID()), workspace.adminBearer(), null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        send(getRequest(BUSINESSES_URL + "/not-a-uuid"), workspace.adminBearer(), null)
                .andExpect(status().isBadRequest());
    }

    private Map<String, Object> withField(Map<String, Object> fields, String name, Object value) {
        fields.put(name, value);
        return fields;
    }
}
