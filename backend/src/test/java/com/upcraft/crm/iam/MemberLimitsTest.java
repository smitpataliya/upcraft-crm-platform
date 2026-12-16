package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

import com.upcraft.crm.iam.support.AbstractMemberIntegrationTest;

/**
 * U-16: the member cap and the daily invitation cap, counted from the database. The limits are lowered for this class
 * (5 members, 3 invitations a day) so the cases do not need 200 rows.
 */
@TestPropertySource(properties = {
        "crm.members.max-members-per-business=5",
        "crm.members.max-invitations-per-business-per-day=3"})
class MemberLimitsTest extends AbstractMemberIntegrationTest {

    // The business is full: another invite is 409 MEMBER_LIMIT_REACHED and nothing is stored or sent.
    @Test
    void invite_whenBusinessHasMaximumMembers_isRefused() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Full Ltd", adminEmail);
        UUID roleId = createRoleFixture(tenantId, "Ordinary");
        for (int memberNumber = 0; memberNumber < 4; memberNumber++) {
            createMemberFixture(tenantId, roleId, uniqueEmail());
        }
        String inviteeEmail = uniqueEmail();

        MvcResult result = postInvite(signIn(adminEmail), inviteeEmail, roleId);

        assertThat(result.getResponse().getStatus()).isEqualTo(409);
        assertThat(json(result).get("code").asString()).isEqualTo("MEMBER_LIMIT_REACHED");
        assertThat(readSuperuserString("select count(*) from app_user where email = ?", inviteeEmail))
                .isEqualTo("0");
        assertThat(recordingInvitationEmailSender.emailsTo(inviteeEmail)).isEmpty();
    }

    // Too many invitations in 24 hours is 429 INVITATION_LIMIT_REACHED; invitations older than a day stop counting.
    @Test
    void invite_whenDailyBudgetIsUsed_isRefusedUntilTheyAgeOut() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Budget Ltd", adminEmail);
        UUID roleId = createRoleFixture(tenantId, "Ordinary");
        String bearer = signIn(adminEmail);
        for (int invitationNumber = 0; invitationNumber < 3; invitationNumber++) {
            assertThat(postInvite(bearer, uniqueEmail(), roleId).getResponse().getStatus()).isEqualTo(201);
        }
        String blockedEmail = uniqueEmail();

        MvcResult blocked = postInvite(bearer, blockedEmail, roleId);

        assertThat(blocked.getResponse().getStatus()).isEqualTo(429);
        assertThat(json(blocked).get("code").asString()).isEqualTo("INVITATION_LIMIT_REACHED");
        assertThat(blocked.getResponse().getHeader("Retry-After")).isNotBlank();
        assertThat(readSuperuserString("select count(*) from app_user where email = ?", blockedEmail))
                .isEqualTo("0");

        executeSuperuserUpdate("update invitation set created_at = now() - interval '2 days' where tenant_id = ?",
                tenantId);

        assertThat(postInvite(bearer, blockedEmail, roleId).getResponse().getStatus()).isEqualTo(201);
    }

    // A resend uses the same daily budget as an invite.
    @Test
    void resend_whenDailyBudgetIsUsed_isRefused() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Resend Budget Ltd", adminEmail);
        UUID roleId = createRoleFixture(tenantId, "Ordinary");
        String bearer = signIn(adminEmail);
        UUID membershipId = inviteAndGetMembershipId(bearer, uniqueEmail(), roleId);
        postInvite(bearer, uniqueEmail(), roleId);
        postInvite(bearer, uniqueEmail(), roleId);
        executeSuperuserUpdate("update invitation set created_at = now() - interval '2 hours' where membership_id = ?",
                membershipId);

        MvcResult result = postResend(bearer, membershipId);

        assertThat(result.getResponse().getStatus()).isEqualTo(429);
        assertThat(json(result).get("code").asString()).isEqualTo("INVITATION_LIMIT_REACHED");
    }
}
