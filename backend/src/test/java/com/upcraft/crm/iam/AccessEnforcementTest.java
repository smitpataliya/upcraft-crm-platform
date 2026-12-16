package com.upcraft.crm.iam;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import com.upcraft.crm.iam.support.AbstractAccessIntegrationTest;

/**
 * A-2, A-3, A-4: an endpoint marked with the page and level it needs lets a member in only when the member's role
 * holds that right; the Admin role always passes; a refusal is a 403 problem+json with the code ACCESS_DENIED and no
 * hint about what the role holds. The test controller in src/test marks one read and one write endpoint on Leads.
 */
class AccessEnforcementTest extends AbstractAccessIntegrationTest {

    private static final String READ_URL = "/api/v1/test-probe/leads-read";
    private static final String WRITE_URL = "/api/v1/test-probe/leads-write";

    // A-2: a role without any row on the page is refused both ways with the same answer.
    @Test
    void endpoint_whenRoleHoldsNothingOnThePage_isRefusedForReadAndWrite() throws Exception {
        UUID tenantId = createBusinessWithAdmin("No Rights Ltd", uniqueEmail());
        UUID roleId = createRoleFixture(tenantId, "Nothing");
        String memberEmail = uniqueEmail();
        createMemberFixture(tenantId, roleId, memberEmail);
        String bearer = signIn(memberEmail);

        mockMvc.perform(get(READ_URL).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
                .andExpect(jsonPath("$.traceId").exists());
        mockMvc.perform(post(WRITE_URL).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    // A-2: read-only lets the member see but not change.
    @Test
    void endpoint_whenRoleHoldsReadOnly_allowsReadAndRefusesWrite() throws Exception {
        UUID tenantId = createBusinessWithAdmin("Read Only Ltd", uniqueEmail());
        UUID roleId = createRoleFixture(tenantId, "Viewer");
        grantFixture(tenantId, roleId, "LEADS", true, false);
        String memberEmail = uniqueEmail();
        createMemberFixture(tenantId, roleId, memberEmail);
        String bearer = signIn(memberEmail);

        mockMvc.perform(get(READ_URL).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(content().string("leads-read-ok"));
        mockMvc.perform(post(WRITE_URL).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    // A-2: read and write lets the member do both.
    @Test
    void endpoint_whenRoleHoldsReadAndWrite_allowsBoth() throws Exception {
        UUID tenantId = createBusinessWithAdmin("Editor Ltd", uniqueEmail());
        UUID roleId = createRoleFixture(tenantId, "Editor");
        grantFixture(tenantId, roleId, "LEADS", true, true);
        String memberEmail = uniqueEmail();
        createMemberFixture(tenantId, roleId, memberEmail);
        String bearer = signIn(memberEmail);

        mockMvc.perform(get(READ_URL).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isOk());
        mockMvc.perform(post(WRITE_URL).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(content().string("leads-write-ok"));
    }

    // A-2: a right on another page does not help.
    @Test
    void endpoint_whenRoleHoldsAnotherPageOnly_isRefused() throws Exception {
        UUID tenantId = createBusinessWithAdmin("Other Page Ltd", uniqueEmail());
        UUID roleId = createRoleFixture(tenantId, "Contacts only");
        grantFixture(tenantId, roleId, "CONTACTS", true, true);
        String memberEmail = uniqueEmail();
        createMemberFixture(tenantId, roleId, memberEmail);

        mockMvc.perform(get(READ_URL).header(HttpHeaders.AUTHORIZATION, signIn(memberEmail)))
                .andExpect(status().isForbidden());
    }

    // A-3: the Admin role holds every page without any stored row.
    @Test
    void endpoint_whenMemberIsAdmin_isAllowedWithoutAnyMatrixRow() throws Exception {
        String adminEmail = uniqueEmail();
        createBusinessWithAdmin("Admin Ltd", adminEmail);
        String bearer = signIn(adminEmail);

        mockMvc.perform(get(READ_URL).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isOk());
        mockMvc.perform(post(WRITE_URL).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isOk());
    }

    // A-4: a changed matrix applies to the very next request (the test turns the rights cache off, so this is the
    // database being read each time; the cache's own bound is proven in CallerAccessCacheTest).
    @Test
    void endpoint_whenMatrixRowChanges_nextRequestSeesTheNewRight() throws Exception {
        UUID tenantId = createBusinessWithAdmin("Change Ltd", uniqueEmail());
        UUID roleId = createRoleFixture(tenantId, "Changing");
        grantFixture(tenantId, roleId, "LEADS", true, false);
        String memberEmail = uniqueEmail();
        createMemberFixture(tenantId, roleId, memberEmail);
        String bearer = signIn(memberEmail);
        mockMvc.perform(post(WRITE_URL).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isForbidden());

        executeSuperuserUpdate("update role_page_access set can_write = true where role_id = ? and page_code = 'LEADS'",
                roleId);

        mockMvc.perform(post(WRITE_URL).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isOk());

        executeSuperuserUpdate("update role_page_access set can_read = false, can_write = false "
                + "where role_id = ? and page_code = 'LEADS'", roleId);

        mockMvc.perform(get(READ_URL).header(HttpHeaders.AUTHORIZATION, bearer)).andExpect(status().isForbidden());
    }

    // A-5: a member of business B never gets business A's rights, even with a role of the same name.
    @Test
    void endpoint_whenAnotherBusinessHasTheSameRoleName_rightsAreNotShared() throws Exception {
        UUID businessA = createBusinessWithAdmin("Business A", uniqueEmail());
        UUID businessB = createBusinessWithAdmin("Business B", uniqueEmail());
        UUID roleInA = createRoleFixture(businessA, "Sales");
        UUID roleInB = createRoleFixture(businessB, "Sales");
        grantFixture(businessA, roleInA, "LEADS", true, true);
        String memberOfA = uniqueEmail();
        String memberOfB = uniqueEmail();
        createMemberFixture(businessA, roleInA, memberOfA);
        createMemberFixture(businessB, roleInB, memberOfB);

        mockMvc.perform(get(READ_URL).header(HttpHeaders.AUTHORIZATION, signIn(memberOfA)))
                .andExpect(status().isOk());
        mockMvc.perform(get(READ_URL).header(HttpHeaders.AUTHORIZATION, signIn(memberOfB)))
                .andExpect(status().isForbidden());
    }

    // No token at all is still 401, not 403.
    @Test
    void endpoint_whenNoToken_isUnauthenticated() throws Exception {
        mockMvc.perform(get(READ_URL))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }
}
