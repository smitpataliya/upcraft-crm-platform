package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import com.upcraft.crm.iam.support.AbstractMemberIntegrationTest;

/**
 * U-9 and U-10: resending and revoking an invitation, and the states in which each is allowed.
 */
class MemberInvitationLifecycleTest extends AbstractMemberIntegrationTest {

    // U-9: a resend gives a new working link and kills the old one; it is audited.
    @Test
    void resend_whenInvited_replacesTheLinkAndAuditsIt() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Resend Ltd", adminEmail);
        String inviteeEmail = uniqueEmail();
        String bearer = signIn(adminEmail);
        UUID membershipId = inviteAndGetMembershipId(bearer, inviteeEmail, adminRoleIdOf(tenantId));
        String oldToken = latestTokenSentTo(inviteeEmail);
        backdateInvitations(membershipId);

        MvcResult resentResult = postResend(bearer, membershipId);
        String newToken = latestTokenSentTo(inviteeEmail);

        assertThat(resentResult.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(resentResult).get("member").get("status").asString()).isEqualTo("INVITED");
        assertThat(newToken).isNotEqualTo(oldToken);
        assertThat(acceptWithPassword(oldToken)).isEqualTo(400);
        assertThat(acceptWithPassword(newToken)).isEqualTo(204);
        assertThat(statusOf(membershipId)).isEqualTo("ACTIVE");
        assertThat(countAudit(tenantId, "MEMBER_INVITATION_RESENT")).isEqualTo(1);
    }

    // U-9: a second resend inside the cooldown is 429 RESEND_TOO_SOON; resending an ACTIVE member is 409.
    @Test
    void resend_whenTooSoonOrNotWaiting_isRefused() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Cooldown Ltd", adminEmail);
        String bearer = signIn(adminEmail);
        UUID membershipId = inviteAndGetMembershipId(bearer, uniqueEmail(), adminRoleIdOf(tenantId));
        UUID activeMembershipId = membershipIdOf(tenantId, adminEmail);

        MvcResult tooSoon = postResend(bearer, membershipId);
        MvcResult notWaiting = postResend(bearer, activeMembershipId);

        assertThat(tooSoon.getResponse().getStatus()).isEqualTo(429);
        assertThat(json(tooSoon).get("code").asString()).isEqualTo("RESEND_TOO_SOON");
        assertThat(tooSoon.getResponse().getHeader("Retry-After")).isNotBlank();
        assertThat(notWaiting.getResponse().getStatus()).isEqualTo(409);
        assertThat(json(notWaiting).get("code").asString()).isEqualTo("INVALID_MEMBER_STATE");
    }

    // U-10: a revoke disables the member, the link stops working, and it is audited.
    @Test
    void revoke_whenInvited_disablesTheMemberAndKillsTheLink() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Revoke Ltd", adminEmail);
        String inviteeEmail = uniqueEmail();
        String bearer = signIn(adminEmail);
        UUID membershipId = inviteAndGetMembershipId(bearer, inviteeEmail, adminRoleIdOf(tenantId));
        String token = latestTokenSentTo(inviteeEmail);

        MvcResult revokedResult = deleteInvitation(bearer, membershipId);

        assertThat(revokedResult.getResponse().getStatus()).isEqualTo(204);
        assertThat(statusOf(membershipId)).isEqualTo("DISABLED");
        assertThat(acceptWithPassword(token)).isEqualTo(400);
        assertThat(statusOf(membershipId)).isEqualTo("DISABLED");
        assertThat(countAudit(tenantId, "MEMBER_INVITATION_REVOKED")).isEqualTo(1);
    }

    // U-9 and U-10: a revoked member who never accepted is invited again by a resend, but cannot be enabled.
    @Test
    void revokedNeverAccepted_canBeReinvitedButNotEnabled() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Reinvite Ltd", adminEmail);
        String inviteeEmail = uniqueEmail();
        String bearer = signIn(adminEmail);
        UUID membershipId = inviteAndGetMembershipId(bearer, inviteeEmail, adminRoleIdOf(tenantId));
        deleteInvitation(bearer, membershipId);

        MvcResult enableResult = patchMember(bearer, membershipId,
                "{\"status\":\"ACTIVE\",\"version\":" + versionOf(membershipId) + "}");
        backdateInvitations(membershipId);
        MvcResult resendResult = postResend(bearer, membershipId);

        assertThat(enableResult.getResponse().getStatus()).isEqualTo(409);
        assertThat(json(enableResult).get("code").asString()).isEqualTo("INVALID_MEMBER_STATE");
        assertThat(resendResult.getResponse().getStatus()).isEqualTo(200);
        assertThat(statusOf(membershipId)).isEqualTo("INVITED");
        assertThat(acceptWithPassword(latestTokenSentTo(inviteeEmail))).isEqualTo(204);
    }

    // A member who already joined cannot have an invitation revoked.
    @Test
    void revoke_whenMemberIsActive_isConflict() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Revoke Active Ltd", adminEmail);

        MvcResult result = deleteInvitation(signIn(adminEmail), membershipIdOf(tenantId, adminEmail));

        assertThat(result.getResponse().getStatus()).isEqualTo(409);
        assertThat(json(result).get("code").asString()).isEqualTo("INVALID_MEMBER_STATE");
    }
}
