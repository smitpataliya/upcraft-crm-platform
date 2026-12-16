package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;

import com.upcraft.crm.iam.access.CallerAccessCache;
import com.upcraft.crm.iam.security.SessionValidityCache;
import com.upcraft.crm.iam.support.AbstractMemberIntegrationTest;

/**
 * U-7 (role part), U-11 and U-12: changing a member's role, disabling and enabling them. The rights are read on every
 * request in tests (the caches are off), so "the next request" proves the change; spies prove that both caches are
 * told to forget the business, which is what makes the change quick when the caches are on.
 */
class MemberUpdateTest extends AbstractMemberIntegrationTest {

    private static final String LEADS_READ_URL = "/api/v1/test-probe/leads-read";
    private static final String LEADS_WRITE_URL = "/api/v1/test-probe/leads-write";
    private static final String VISIBLE_TENANTS_URL = "/api/v1/test-probe/visible-tenants";

    @MockitoSpyBean
    private CallerAccessCache callerAccessCache;

    @MockitoSpyBean
    private SessionValidityCache sessionValidityCache;

    // U-11: a role change takes effect on the member's next request, is audited with role ids and tells both caches.
    @Test
    void changeRole_whenAdminChangesIt_takesEffectAtOnceAndIsAudited() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Role Change Ltd", adminEmail);
        UUID readerRoleId = createRoleFixture(tenantId, "Reader");
        grantFixture(tenantId, readerRoleId, "LEADS", true, false);
        UUID writerRoleId = createRoleFixture(tenantId, "Writer");
        grantFixture(tenantId, writerRoleId, "LEADS", true, true);
        String memberEmail = uniqueEmail();
        createMemberFixture(tenantId, readerRoleId, memberEmail);
        UUID membershipId = membershipIdOf(tenantId, memberEmail);
        String memberBearer = signIn(memberEmail);
        assertThat(mockMvc.perform(post(LEADS_WRITE_URL).header(HttpHeaders.AUTHORIZATION, memberBearer))
                .andReturn().getResponse().getStatus()).isEqualTo(403);

        MvcResult changedResult = patchMember(signIn(adminEmail), membershipId,
                "{\"roleId\":\"" + writerRoleId + "\",\"version\":" + versionOf(membershipId) + "}");

        assertThat(changedResult.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(changedResult).get("roleName").asString()).isEqualTo("Writer");
        assertThat(mockMvc.perform(post(LEADS_WRITE_URL).header(HttpHeaders.AUTHORIZATION, memberBearer))
                .andReturn().getResponse().getStatus()).isEqualTo(200);
        verify(callerAccessCache).forgetBusiness(tenantId);
        verify(sessionValidityCache).forgetBusiness(tenantId);
        assertThat(countAudit(tenantId, "MEMBER_ROLE_CHANGED")).isEqualTo(1);
        String changes = readSuperuserString("select changes::text from audit_log where tenant_id = ? "
                + "and action = 'MEMBER_ROLE_CHANGED'", tenantId);
        assertThat(changes).contains(readerRoleId.toString()).contains(writerRoleId.toString());
    }

    // U-11: a version that is not the current one is 409 MEMBER_VERSION_CONFLICT and nothing changes.
    @Test
    void changeRole_whenVersionOutdated_isConflictAndChangesNothing() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Stale Ltd", adminEmail);
        UUID readerRoleId = createRoleFixture(tenantId, "Reader");
        String memberEmail = uniqueEmail();
        createMemberFixture(tenantId, readerRoleId, memberEmail);
        UUID membershipId = membershipIdOf(tenantId, memberEmail);
        long currentVersion = versionOf(membershipId);

        MvcResult staleResult = patchMember(signIn(adminEmail), membershipId,
                "{\"roleId\":\"" + adminRoleIdOf(tenantId) + "\",\"version\":" + (currentVersion + 5) + "}");

        assertThat(staleResult.getResponse().getStatus()).isEqualTo(409);
        assertThat(json(staleResult).get("code").asString()).isEqualTo("MEMBER_VERSION_CONFLICT");
        assertThat(versionOf(membershipId)).isEqualTo(currentVersion);
        assertThat(readSuperuserString("select role_id::text from tenant_membership where id = ?", membershipId))
                .isEqualTo(readerRoleId.toString());
    }

    // U-7: an unknown role, another business's role and a deleted role are 404; an empty or INVITED change is 400.
    @Test
    void changeRole_whenRoleNotUsableOrChangeInvalid_isRefused() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Bad Change Ltd", adminEmail);
        UUID readerRoleId = createRoleFixture(tenantId, "Reader");
        UUID deletedRoleId = createRoleFixture(tenantId, "Gone");
        executeSuperuserUpdate("update role set status = 9, deleted_at = now() where id = ?", deletedRoleId);
        UUID foreignRoleId = createRoleFixture(createTenantFixture("Foreign Ltd"), "Foreign");
        String memberEmail = uniqueEmail();
        createMemberFixture(tenantId, readerRoleId, memberEmail);
        UUID membershipId = membershipIdOf(tenantId, memberEmail);
        String bearer = signIn(adminEmail);
        String versionPart = ",\"version\":" + versionOf(membershipId) + "}";

        MvcResult unknown = patchMember(bearer, membershipId, "{\"roleId\":\"" + UUID.randomUUID() + "\"" + versionPart);
        MvcResult foreign = patchMember(bearer, membershipId, "{\"roleId\":\"" + foreignRoleId + "\"" + versionPart);
        MvcResult deleted = patchMember(bearer, membershipId, "{\"roleId\":\"" + deletedRoleId + "\"" + versionPart);
        MvcResult empty = patchMember(bearer, membershipId, "{\"version\":" + versionOf(membershipId) + "}");
        MvcResult invitedStatus = patchMember(bearer, membershipId,
                "{\"status\":\"INVITED\"" + versionPart);

        assertThat(unknown.getResponse().getStatus()).isEqualTo(404);
        assertThat(foreign.getResponse().getStatus()).isEqualTo(404);
        assertThat(deleted.getResponse().getStatus()).isEqualTo(404);
        assertThat(empty.getResponse().getStatus()).isEqualTo(400);
        assertThat(invitedStatus.getResponse().getStatus()).isEqualTo(400);
        assertThat(readSuperuserString("select role_id::text from tenant_membership where id = ?", membershipId))
                .isEqualTo(readerRoleId.toString());
    }

    // U-12: a disabled member is refused on the next request, other businesses of the account still work, and
    // enabling a member who once accepted restores access; both steps are audited.
    @Test
    void disableThenEnable_whenMemberJoinedBefore_cutsAndRestoresAccess() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Disable Ltd", adminEmail);
        UUID readerRoleId = createRoleFixture(tenantId, "Reader");
        grantFixture(tenantId, readerRoleId, "LEADS", true, false);
        String memberEmail = uniqueEmail();
        String adminBearer = signIn(adminEmail);
        UUID membershipId = inviteAndGetMembershipId(adminBearer, memberEmail, readerRoleId);
        assertThat(acceptWithPassword(latestTokenSentTo(memberEmail))).isEqualTo(204);
        String memberBearer = signIn(memberEmail);
        assertThat(mockMvc.perform(get(LEADS_READ_URL).header(HttpHeaders.AUTHORIZATION, memberBearer))
                .andReturn().getResponse().getStatus()).isEqualTo(200);

        MvcResult disabledResult = patchMember(adminBearer, membershipId,
                "{\"status\":\"DISABLED\",\"version\":" + versionOf(membershipId) + "}");

        assertThat(disabledResult.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(disabledResult).get("status").asString()).isEqualTo("DISABLED");
        assertThat(mockMvc.perform(get(LEADS_READ_URL).header(HttpHeaders.AUTHORIZATION, memberBearer))
                .andReturn().getResponse().getStatus()).isIn(401, 403);
        verify(callerAccessCache).forgetBusiness(tenantId);
        verify(sessionValidityCache).forgetBusiness(tenantId);

        MvcResult enabledResult = patchMember(adminBearer, membershipId,
                "{\"status\":\"ACTIVE\",\"version\":" + versionOf(membershipId) + "}");

        assertThat(enabledResult.getResponse().getStatus()).isEqualTo(200);
        assertThat(statusOf(membershipId)).isEqualTo("ACTIVE");
        assertThat(mockMvc.perform(get(LEADS_READ_URL).header(HttpHeaders.AUTHORIZATION, signIn(memberEmail)))
                .andReturn().getResponse().getStatus()).isEqualTo(200);
        assertThat(countAudit(tenantId, "MEMBER_DISABLED")).isEqualTo(1);
        assertThat(countAudit(tenantId, "MEMBER_ENABLED")).isEqualTo(1);
    }

    // U-12: disabling a member in one business leaves the same account's other business working, and the disabled
    // business can no longer be chosen.
    @Test
    void disable_whenAccountHasAnotherBusiness_otherBusinessKeepsWorking() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Disable A Ltd", adminEmail);
        UUID otherTenantId = createTenantFixture("Disable B Ltd");
        UUID readerRoleId = createRoleFixture(tenantId, "Reader");
        String sharedEmail = uniqueEmail();
        UUID sharedUserId = createUserFixture(sharedEmail, PASSWORD);
        executeSuperuserUpdate("insert into tenant_membership (id, tenant_id, user_id, role_id, membership_status) "
                + "values (?, ?, ?, ?, 'ACTIVE')", UUID.randomUUID(), tenantId, sharedUserId, readerRoleId);
        createMembershipFixture(otherTenantId, sharedUserId);
        UUID membershipId = membershipIdOf(tenantId, sharedEmail);

        patchMember(signIn(adminEmail), membershipId,
                "{\"status\":\"DISABLED\",\"version\":" + versionOf(membershipId) + "}");
        String sharedBearer = signIn(sharedEmail);

        MvcResult visibleResult = mockMvc.perform(get(VISIBLE_TENANTS_URL)
                .header(HttpHeaders.AUTHORIZATION, sharedBearer)).andReturn();
        assertThat(visibleResult.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(visibleResult).size()).isEqualTo(1);
        assertThat(json(visibleResult).get(0).asString()).isEqualTo(otherTenantId.toString());
    }
}
