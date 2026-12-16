package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import com.upcraft.crm.iam.support.AbstractMemberIntegrationTest;

/**
 * U-5: the member endpoints are for the Admin role only. A member holding every grantable page is still refused on
 * every endpoint, and nothing is created or changed; without a token every endpoint answers 401.
 */
class MemberAccessTest extends AbstractMemberIntegrationTest {

    // Every member endpoint refuses a non-admin member with 403 and changes nothing.
    @Test
    void memberEndpoints_whenCallerIsNotAdmin_areRefusedAndChangeNothing() throws Exception {
        UUID tenantId = createBusinessWithAdmin("Access Ltd", uniqueEmail());
        UUID roleId = createRoleFixture(tenantId, "Manager");
        grantFixture(tenantId, roleId, "LEADS", true, true);
        grantFixture(tenantId, roleId, "BUSINESS_SETTINGS", true, true);
        String managerEmail = uniqueEmail();
        createMemberFixture(tenantId, roleId, managerEmail);
        String waitingEmail = uniqueEmail();
        UUID waitingMembershipId = inviteAndGetMembershipId(signIn(adminEmailOf(tenantId)), waitingEmail, roleId);
        String bearer = signIn(managerEmail);
        long versionBefore = versionOf(waitingMembershipId);

        MvcResult list = getMembers(bearer);
        MvcResult invite = postInvite(bearer, uniqueEmail(), roleId);
        MvcResult patch = patchMember(bearer, waitingMembershipId,
                "{\"roleId\":\"" + adminRoleIdOf(tenantId) + "\",\"version\":" + versionBefore + "}");
        MvcResult resend = postResend(bearer, waitingMembershipId);
        MvcResult revoke = deleteInvitation(bearer, waitingMembershipId);

        for (MvcResult refused : new MvcResult[] {list, invite, patch, resend, revoke}) {
            assertThat(refused.getResponse().getStatus()).isEqualTo(403);
            assertThat(json(refused).get("code").asString()).isEqualTo("ACCESS_DENIED");
        }
        assertThat(readSuperuserString("select count(*) from tenant_membership where tenant_id = ?", tenantId))
                .isEqualTo("3");
        assertThat(statusOf(waitingMembershipId)).isEqualTo("INVITED");
        assertThat(versionOf(waitingMembershipId)).isEqualTo(versionBefore);
    }

    // Without a token every member endpoint is 401.
    @Test
    void memberEndpoints_whenNoToken_areUnauthorized() throws Exception {
        UUID someId = UUID.randomUUID();

        assertThat(mockMvc.perform(get(MEMBERS_URL)).andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(mockMvc.perform(withJson(post(MEMBERS_URL), inviteBody("a@example.test", someId)))
                .andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(mockMvc.perform(delete(MEMBERS_URL + "/" + someId + "/invitation"))
                .andReturn().getResponse().getStatus()).isEqualTo(401);
    }

    /**
     * Returns the email of the one Admin that the fixture created for a business.
     */
    private String adminEmailOf(UUID tenantId) {
        return readSuperuserString("select u.email from tenant_membership m join app_user u on u.id = m.user_id "
                + "where m.tenant_id = ? and m.role_id = (select id from role where tenant_id = ? and is_system)",
                tenantId, tenantId);
    }
}
