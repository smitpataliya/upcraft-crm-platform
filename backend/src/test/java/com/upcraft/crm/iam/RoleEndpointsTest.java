package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.upcraft.crm.iam.support.AbstractAccessIntegrationTest;

/**
 * A-6 to A-12: the role and matrix endpoints, from the Admin's side. Everything goes through the real login, the
 * real method security and a real PostgreSQL database that the application reaches as the non-owner role.
 */
class RoleEndpointsTest extends AbstractAccessIntegrationTest {

    private static final String ROLES_URL = "/api/v1/roles";
    private static final int PAGE_COUNT = 27;
    private static final int ADMIN_ONLY_PAGE_COUNT = 3;

    // A-6: the Admin lists the roles; the system role is flagged and counts its member.
    @Test
    void listRoles_whenAdminAsks_showsTheSystemRoleWithItsMemberCount() throws Exception {
        String adminEmail = uniqueEmail();
        createBusinessWithAdmin("List Ltd", adminEmail);

        mockMvc.perform(get(ROLES_URL).header(HttpHeaders.AUTHORIZATION, signIn(adminEmail)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("ADMIN"))
                .andExpect(jsonPath("$[0].system").value(true))
                .andExpect(jsonPath("$[0].memberCount").value(1));
    }

    // A-6: the role pages are for the Admin only; a member with every grantable page is still refused.
    @Test
    void roleEndpoints_whenMemberIsNotAdmin_areRefusedEvenWithEveryOtherPage() throws Exception {
        UUID tenantId = createBusinessWithAdmin("Not Admin Ltd", uniqueEmail());
        UUID roleId = createRoleFixture(tenantId, "Manager");
        grantFixture(tenantId, roleId, "LEADS", true, true);
        grantFixture(tenantId, roleId, "BUSINESS_SETTINGS", true, true);
        String memberEmail = uniqueEmail();
        createMemberFixture(tenantId, roleId, memberEmail);
        String bearer = signIn(memberEmail);

        mockMvc.perform(get(ROLES_URL).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        mockMvc.perform(withJson(post(ROLES_URL), "{\"name\":\"Sneaky\"}").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/pages").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isForbidden());
        assertThat(readSuperuserString("select count(*) from role where tenant_id = ?", tenantId)).isEqualTo("2");
    }

    // A-6: the page list has every page in menu order and flags the three admin-only pages.
    @Test
    void listPages_whenAdminAsks_returnsTheRegistry() throws Exception {
        String adminEmail = uniqueEmail();
        createBusinessWithAdmin("Pages Ltd", adminEmail);

        MvcResult pagesResult = mockMvc.perform(get("/api/v1/pages")
                        .header(HttpHeaders.AUTHORIZATION, signIn(adminEmail)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(PAGE_COUNT))
                .andExpect(jsonPath("$[0].code").value("DASHBOARD"))
                .andReturn();

        long adminOnlyCount = JSON_MAPPER.readTree(pagesResult.getResponse().getContentAsString()).valueStream()
                .filter(pageNode -> pageNode.get("adminOnly").asBoolean()).count();
        assertThat(adminOnlyCount).isEqualTo(ADMIN_ONLY_PAGE_COUNT);
    }

    // A-7: a new role starts with no access at all, and its creation is written to the audit log.
    @Test
    void createRole_whenNameIsFree_startsEmptyAndIsAudited() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Create Ltd", adminEmail);

        MvcResult createdResult = mockMvc.perform(withJson(post(ROLES_URL),
                        "{\"name\":\"  Sales rep \",\"description\":\"Works the leads\"}")
                        .header(HttpHeaders.AUTHORIZATION, signIn(adminEmail)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Sales rep"))
                .andExpect(jsonPath("$.system").value(false))
                .andExpect(jsonPath("$.memberCount").value(0))
                .andExpect(jsonPath("$.pages.length()").value(PAGE_COUNT))
                .andExpect(jsonPath("$.pages[?(@.read == true)]").isEmpty())
                .andReturn();

        String roleId = JSON_MAPPER.readTree(createdResult.getResponse().getContentAsString()).get("id").asString();
        assertThat(readSuperuserString("select count(*) from audit_log where tenant_id = ? "
                + "and action = 'ROLE_CREATED' and entity_id = ?::uuid", tenantId, roleId)).isEqualTo("1");
    }

    // A-7: a name is unique in the business ignoring letter case; blank and too long names are 400.
    @Test
    void createRole_whenNameTakenOrInvalid_isRefused() throws Exception {
        String adminEmail = uniqueEmail();
        createBusinessWithAdmin("Names Ltd", adminEmail);
        String bearer = signIn(adminEmail);
        mockMvc.perform(withJson(post(ROLES_URL), "{\"name\":\"Support\"}").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isCreated());

        mockMvc.perform(withJson(post(ROLES_URL), "{\"name\":\"SUPPORT\"}").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROLE_NAME_TAKEN"));
        mockMvc.perform(withJson(post(ROLES_URL), "{\"name\":\"admin\"}").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROLE_NAME_TAKEN"));
        mockMvc.perform(withJson(post(ROLES_URL), "{\"name\":\"   \"}").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isBadRequest());
        mockMvc.perform(withJson(post(ROLES_URL), "{\"name\":\"" + "x".repeat(101) + "\"}")
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isBadRequest());
    }

    // A-7: a business cannot have more roles than the configured limit.
    @Test
    void createRole_whenLimitReached_isRefused() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Limit Ltd", adminEmail);
        for (int roleNumber = 1; roleNumber < 50; roleNumber++) {
            createRoleFixture(tenantId, "Filler " + roleNumber);
        }

        mockMvc.perform(withJson(post(ROLES_URL), "{\"name\":\"One too many\"}")
                        .header(HttpHeaders.AUTHORIZATION, signIn(adminEmail)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROLE_LIMIT_REACHED"));
    }

    // A-8: saving a matrix stores it, bumps the version, audits the page-by-page change, and the member's very
    // next request is judged by the new matrix.
    @Test
    void updateAccess_whenMatrixSaved_appliesAtOnceAndIsAudited() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Matrix Ltd", adminEmail);
        UUID roleId = createRoleFixture(tenantId, "Agent");
        String memberEmail = uniqueEmail();
        createMemberFixture(tenantId, roleId, memberEmail);
        String adminBearer = signIn(adminEmail);
        String memberBearer = signIn(memberEmail);
        long versionBefore = readVersion(roleId, adminBearer);
        mockMvc.perform(get("/api/v1/test-probe/leads-read").header(HttpHeaders.AUTHORIZATION, memberBearer))
                .andExpect(status().isForbidden());

        mockMvc.perform(withJson(put(ROLES_URL + "/" + roleId + "/access"),
                        "{\"version\":" + versionBefore + ",\"pages\":["
                                + "{\"pageCode\":\"LEADS\",\"read\":true,\"write\":true},"
                                + "{\"pageCode\":\"CONTACTS\",\"read\":true,\"write\":false}]}")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(versionBefore + 1))
                .andExpect(jsonPath("$.pages[?(@.pageCode == 'LEADS')].write").value(true))
                .andExpect(jsonPath("$.pages[?(@.pageCode == 'CONTACTS')].read").value(true))
                .andExpect(jsonPath("$.pages[?(@.pageCode == 'CONTACTS')].write").value(false))
                .andExpect(jsonPath("$.pages[?(@.pageCode == 'DEALS')].read").value(false));

        mockMvc.perform(get("/api/v1/test-probe/leads-read").header(HttpHeaders.AUTHORIZATION, memberBearer))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/test-probe/leads-write").header(HttpHeaders.AUTHORIZATION, memberBearer))
                .andExpect(status().isOk());
        // A new role starts at access version 1; one matrix change makes it 2.
        assertThat(readSuperuserString("select access_version::text from role where id = ?", roleId)).isEqualTo("2");
        String auditChanges = readSuperuserString("select changes::text from audit_log where tenant_id = ? "
                + "and action = 'ROLE_ACCESS_CHANGED' and entity_id = ?", tenantId, roleId);
        assertThat(auditChanges).contains("LEADS", "CONTACTS", "NONE", "WRITE", "READ");
        assertThat(readSuperuserString("select actor_user_id is not null from audit_log where tenant_id = ? "
                + "and action = 'ROLE_ACCESS_CHANGED'", tenantId)).isEqualTo("t");
    }

    // A-8: a second save replaces the whole matrix: a page left out loses its right, and rows are never deleted.
    @Test
    void updateAccess_whenPageLeftOut_losesItsRightWithoutDeletingTheRow() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Replace Ltd", adminEmail);
        UUID roleId = createRoleFixture(tenantId, "Replaceable");
        grantFixture(tenantId, roleId, "LEADS", true, true);
        grantFixture(tenantId, roleId, "CONTACTS", true, false);
        String adminBearer = signIn(adminEmail);

        mockMvc.perform(withJson(put(ROLES_URL + "/" + roleId + "/access"),
                        "{\"version\":" + readVersion(roleId, adminBearer) + ",\"pages\":["
                                + "{\"pageCode\":\"CONTACTS\",\"read\":true,\"write\":false}]}")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.pages[?(@.pageCode == 'LEADS')].read").value(false));

        assertThat(readSuperuserString("select can_read::text || can_write::text from role_page_access "
                + "where role_id = ? and page_code = 'LEADS'", roleId)).isEqualTo("falsefalse");
        assertThat(readSuperuserString("select count(*) from role_page_access where role_id = ?", roleId))
                .isEqualTo("2");
    }

    // A-9: an invalid matrix is refused with its own code and stores nothing.
    @Test
    void updateAccess_whenMatrixInvalid_isRefusedAndStoresNothing() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Invalid Ltd", adminEmail);
        UUID roleId = createRoleFixture(tenantId, "Target");
        String adminBearer = signIn(adminEmail);
        long version = readVersion(roleId, adminBearer);
        String url = ROLES_URL + "/" + roleId + "/access";

        expectMatrixRefusal(url, adminBearer, version, "{\"pageCode\":\"LEADS\",\"read\":false,\"write\":true}",
                "INVALID_ACCESS_MATRIX");
        expectMatrixRefusal(url, adminBearer, version, "{\"pageCode\":\"NO_SUCH_PAGE\",\"read\":true,\"write\":false}",
                "INVALID_ACCESS_MATRIX");
        expectMatrixRefusal(url, adminBearer, version, "{\"pageCode\":\"LEADS\",\"read\":true,\"write\":false},"
                + "{\"pageCode\":\"LEADS\",\"read\":true,\"write\":true}", "INVALID_ACCESS_MATRIX");
        expectMatrixRefusal(url, adminBearer, version, "{\"pageCode\":\"USERS\",\"read\":true,\"write\":false}",
                "PAGE_NOT_GRANTABLE");
        expectMatrixRefusal(url, adminBearer, version, "{\"pageCode\":\"ROLES_AND_ACCESS\",\"read\":true,"
                + "\"write\":true}", "PAGE_NOT_GRANTABLE");
        expectMatrixRefusal(url, adminBearer, version, "{\"pageCode\":\"API_KEYS\",\"read\":true,\"write\":false}",
                "PAGE_NOT_GRANTABLE");

        assertThat(readSuperuserString("select count(*) from role_page_access where role_id = ?", roleId))
                .isEqualTo("0");
        assertThat(readSuperuserString("select count(*) from audit_log where tenant_id = ? "
                + "and action = 'ROLE_ACCESS_CHANGED'", tenantId)).isEqualTo("0");
    }

    // A-9: listing an admin-only page with no right at all is allowed (it is a no-op row).
    @Test
    void updateAccess_whenAdminOnlyPageListedWithNoRight_isAccepted() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("No-op Ltd", adminEmail);
        UUID roleId = createRoleFixture(tenantId, "Quiet");
        String adminBearer = signIn(adminEmail);

        mockMvc.perform(withJson(put(ROLES_URL + "/" + roleId + "/access"),
                        "{\"version\":" + readVersion(roleId, adminBearer) + ",\"pages\":["
                                + "{\"pageCode\":\"USERS\",\"read\":false,\"write\":false}]}")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isOk());
    }

    // A-10: two editors open the same role; the second one's save is refused instead of silently overwriting.
    @Test
    void updateAccess_whenSavedFromAnOutdatedVersion_isRefusedWith409() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Race Ltd", adminEmail);
        UUID roleId = createRoleFixture(tenantId, "Shared");
        String adminBearer = signIn(adminEmail);
        long loadedVersion = readVersion(roleId, adminBearer);
        String url = ROLES_URL + "/" + roleId + "/access";
        mockMvc.perform(withJson(put(url), "{\"version\":" + loadedVersion
                        + ",\"pages\":[{\"pageCode\":\"LEADS\",\"read\":true,\"write\":false}]}")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isOk());

        mockMvc.perform(withJson(put(url), "{\"version\":" + loadedVersion
                        + ",\"pages\":[{\"pageCode\":\"DEALS\",\"read\":true,\"write\":true}]}")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROLE_VERSION_CONFLICT"));
        mockMvc.perform(withJson(patch(ROLES_URL + "/" + roleId), "{\"name\":\"Renamed\",\"version\":" + loadedVersion + "}")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROLE_VERSION_CONFLICT"));

        assertThat(readSuperuserString("select can_read::text from role_page_access "
                + "where role_id = ? and page_code = 'LEADS'", roleId)).isEqualTo("true");
        assertThat(readSuperuserString("select count(*) from role_page_access where role_id = ? "
                + "and page_code = 'DEALS'", roleId)).isEqualTo("0");
    }

    // A-11: rename keeps the matrix, refuses a taken name, and is audited.
    @Test
    void updateRole_whenRenamed_keepsMatrixAndRefusesTakenName() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Rename Ltd", adminEmail);
        UUID roleId = createRoleFixture(tenantId, "Old name");
        createRoleFixture(tenantId, "Taken");
        grantFixture(tenantId, roleId, "LEADS", true, false);
        String adminBearer = signIn(adminEmail);
        long version = readVersion(roleId, adminBearer);

        mockMvc.perform(withJson(patch(ROLES_URL + "/" + roleId), "{\"name\":\"taken\",\"version\":" + version + "}")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROLE_NAME_TAKEN"));
        mockMvc.perform(withJson(patch(ROLES_URL + "/" + roleId),
                        "{\"name\":\"New name\",\"description\":\"Fresh\",\"version\":" + version + "}")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New name"))
                .andExpect(jsonPath("$.description").value("Fresh"))
                .andExpect(jsonPath("$.pages[?(@.pageCode == 'LEADS')].read").value(true));

        assertThat(readSuperuserString("select count(*) from audit_log where tenant_id = ? "
                + "and action = 'ROLE_UPDATED' and entity_id = ?", tenantId, roleId)).isEqualTo("1");
    }

    // A-11: the system Admin role cannot be renamed, changed or deleted by anyone.
    @Test
    void systemRole_whenChangedOrDeleted_isRefused() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("System Ltd", adminEmail);
        UUID adminRoleId = adminRoleIdOf(tenantId);
        String adminBearer = signIn(adminEmail);
        long version = readVersion(adminRoleId, adminBearer);

        mockMvc.perform(withJson(patch(ROLES_URL + "/" + adminRoleId), "{\"name\":\"Boss\",\"version\":" + version + "}")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SYSTEM_ROLE_READ_ONLY"));
        mockMvc.perform(withJson(put(ROLES_URL + "/" + adminRoleId + "/access"),
                        "{\"version\":" + version + ",\"pages\":[]}").header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SYSTEM_ROLE_READ_ONLY"));
        mockMvc.perform(delete(ROLES_URL + "/" + adminRoleId).header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SYSTEM_ROLE_READ_ONLY"));

        mockMvc.perform(get(ROLES_URL + "/" + adminRoleId).header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("ADMIN"))
                .andExpect(jsonPath("$.pages[?(@.read == false)]").isEmpty())
                .andExpect(jsonPath("$.pages[?(@.write == false)]").isEmpty());
    }

    // A-12: a role that someone holds cannot be deleted; an unused one can, is then gone, and its name is free again.
    @Test
    void deleteRole_whenInUseIsRefused_andWhenUnusedIsSoftDeleted() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Delete Ltd", adminEmail);
        UUID usedRoleId = createRoleFixture(tenantId, "Used");
        createMemberFixture(tenantId, usedRoleId, uniqueEmail());
        UUID unusedRoleId = createRoleFixture(tenantId, "Unused");
        String adminBearer = signIn(adminEmail);

        mockMvc.perform(delete(ROLES_URL + "/" + usedRoleId).header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROLE_IN_USE"));
        mockMvc.perform(delete(ROLES_URL + "/" + unusedRoleId).header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isNoContent());

        mockMvc.perform(get(ROLES_URL + "/" + unusedRoleId).header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));
        assertThat(readSuperuserString("select status::text || (deleted_at is not null)::text from role where id = ?",
                unusedRoleId)).isEqualTo("9true");
        mockMvc.perform(withJson(post(ROLES_URL), "{\"name\":\"Unused\"}").header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isCreated());
        assertThat(readSuperuserString("select count(*) from audit_log where tenant_id = ? "
                + "and action = 'ROLE_DELETED' and entity_id = ?", tenantId, unusedRoleId)).isEqualTo("1");
    }

    // A-12: a role that only a disabled member holds is still in use, so history is never orphaned.
    @Test
    void deleteRole_whenOnlyADisabledMemberHoldsIt_isStillRefused() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Disabled Ltd", adminEmail);
        UUID roleId = createRoleFixture(tenantId, "Held by disabled");
        createMemberFixture(tenantId, roleId, uniqueEmail());
        executeSuperuserUpdate("update tenant_membership set membership_status = 'DISABLED' where role_id = ?", roleId);

        mockMvc.perform(delete(ROLES_URL + "/" + roleId).header(HttpHeaders.AUTHORIZATION, signIn(adminEmail)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ROLE_IN_USE"));
    }

    // A-13: cloning copies the matrix into a new role; cloning Admin gives every page that can be granted.
    @Test
    void cloneRole_whenSourceIsOrdinaryOrAdmin_copiesWhatCanBeGranted() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Clone Ltd", adminEmail);
        UUID sourceRoleId = createRoleFixture(tenantId, "Source");
        grantFixture(tenantId, sourceRoleId, "LEADS", true, true);
        grantFixture(tenantId, sourceRoleId, "CONTACTS", true, false);
        String adminBearer = signIn(adminEmail);

        mockMvc.perform(withJson(post(ROLES_URL + "/" + sourceRoleId + "/clone"), "{\"name\":\"Source copy\"}")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Source copy"))
                .andExpect(jsonPath("$.pages[?(@.pageCode == 'LEADS')].write").value(true))
                .andExpect(jsonPath("$.pages[?(@.pageCode == 'CONTACTS')].read").value(true))
                .andExpect(jsonPath("$.pages[?(@.pageCode == 'CONTACTS')].write").value(false))
                .andExpect(jsonPath("$.pages[?(@.pageCode == 'DEALS')].read").value(false));
        MvcResult adminCloneResult = mockMvc.perform(withJson(
                        post(ROLES_URL + "/" + adminRoleIdOf(tenantId) + "/clone"), "{\"name\":\"Almost admin\"}")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isCreated())
                .andReturn();

        long grantedPages = JSON_MAPPER.readTree(adminCloneResult.getResponse().getContentAsString()).get("pages")
                .valueStream().filter(pageNode -> pageNode.get("write").asBoolean()).count();
        assertThat(grantedPages).isEqualTo(PAGE_COUNT - ADMIN_ONLY_PAGE_COUNT);
        assertThat(readSuperuserString("select count(*) from role_page_access where role_id = "
                + "(select id from role where tenant_id = ? and name = 'Almost admin') "
                + "and page_code in ('USERS', 'ROLES_AND_ACCESS', 'API_KEYS')", tenantId)).isEqualTo("0");
        assertThat(readSuperuserString("select count(*) from audit_log where tenant_id = ? "
                + "and action = 'ROLE_CLONED'", tenantId)).isEqualTo("2");
    }

    // A-5: a role id from another business looks exactly like a role that does not exist.
    @Test
    void roleEndpoints_whenRoleBelongsToAnotherBusiness_answerNotFound() throws Exception {
        String adminEmail = uniqueEmail();
        createBusinessWithAdmin("Mine Ltd", adminEmail);
        UUID otherTenantId = createBusinessWithAdmin("Theirs Ltd", uniqueEmail());
        UUID foreignRoleId = createRoleFixture(otherTenantId, "Foreign");
        String adminBearer = signIn(adminEmail);

        mockMvc.perform(get(ROLES_URL + "/" + foreignRoleId).header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete(ROLES_URL + "/" + foreignRoleId).header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isNotFound());
        mockMvc.perform(withJson(put(ROLES_URL + "/" + foreignRoleId + "/access"),
                        "{\"version\":0,\"pages\":[{\"pageCode\":\"LEADS\",\"read\":true,\"write\":false}]}")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isNotFound());
        mockMvc.perform(withJson(post(ROLES_URL + "/" + foreignRoleId + "/clone"), "{\"name\":\"Stolen\"}")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(ROLES_URL).header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(jsonPath("$.length()").value(1));
        assertThat(readSuperuserString("select count(*) from role_page_access where role_id = ?", foreignRoleId))
                .isEqualTo("0");
    }

    // A-14: /me/access tells the member what the menu may show, and matches what the API enforces.
    @Test
    void myAccess_whenMemberAsks_matchesTheMatrix() throws Exception {
        UUID tenantId = createBusinessWithAdmin("Me Ltd", uniqueEmail());
        UUID roleId = createRoleFixture(tenantId, "Viewer");
        grantFixture(tenantId, roleId, "LEADS", true, false);
        String memberEmail = uniqueEmail();
        createMemberFixture(tenantId, roleId, memberEmail);

        mockMvc.perform(get("/api/v1/me/access").header(HttpHeaders.AUTHORIZATION, signIn(memberEmail)))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.role.name").value("Viewer"))
                .andExpect(jsonPath("$.role.system").value(false))
                .andExpect(jsonPath("$.pages.LEADS.read").value(true))
                .andExpect(jsonPath("$.pages.LEADS.write").value(false))
                .andExpect(jsonPath("$.pages.DEALS.read").value(false))
                .andExpect(jsonPath("$.pages.USERS.read").value(false));
    }

    // A-14: for the Admin every page, including the admin-only ones, reads and writes.
    @Test
    void myAccess_whenAdminAsks_showsEveryPageWithReadAndWrite() throws Exception {
        String adminEmail = uniqueEmail();
        createBusinessWithAdmin("Me Admin Ltd", adminEmail);

        mockMvc.perform(get("/api/v1/me/access").header(HttpHeaders.AUTHORIZATION, signIn(adminEmail)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role.system").value(true))
                .andExpect(jsonPath("$.pages.USERS.write").value(true))
                .andExpect(jsonPath("$.pages.ROLES_AND_ACCESS.write").value(true))
                .andExpect(jsonPath("$.pages.LEADS.write").value(true));
        mockMvc.perform(get("/api/v1/me/access")).andExpect(status().isUnauthorized());
    }

    /**
     * Adds a JSON body and content type to a request builder.
     */
    private MockHttpServletRequestBuilder withJson(MockHttpServletRequestBuilder requestBuilder, String jsonBody) {
        return requestBuilder.contentType(MediaType.APPLICATION_JSON).content(jsonBody);
    }

    /**
     * Reads the current version of a role as the editor would before saving.
     */
    private long readVersion(UUID roleId, String adminBearer) throws Exception {
        MvcResult roleResult = mockMvc.perform(get(ROLES_URL + "/" + roleId)
                .header(HttpHeaders.AUTHORIZATION, adminBearer)).andExpect(status().isOk()).andReturn();
        return JSON_MAPPER.readTree(roleResult.getResponse().getContentAsString()).get("version").asLong();
    }

    /**
     * Sends a matrix with one bad part and expects a 400 with the given code.
     */
    private ResultActions expectMatrixRefusal(String url, String adminBearer, long version, String pageRows,
            String expectedCode) throws Exception {
        return mockMvc.perform(withJson(put(url), "{\"version\":" + version + ",\"pages\":[" + pageRows + "]}")
                        .header(HttpHeaders.AUTHORIZATION, adminBearer))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(expectedCode));
    }
}
