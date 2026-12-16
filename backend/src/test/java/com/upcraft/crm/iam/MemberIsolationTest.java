package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.iam.support.AbstractMemberIntegrationTest;

/**
 * U-6: business A's Admin can neither see nor change business B's members, and an invite always lands in the
 * caller's own business. Row-Level Security makes B's rows look absent (404), not forbidden.
 */
class MemberIsolationTest extends AbstractMemberIntegrationTest {

    // Reading, changing, resending and revoking a member of another business all answer 404 and change nothing.
    @Test
    void memberOfAnotherBusiness_whenTouched_isNotFoundAndUnchanged() throws Exception {
        String adminAEmail = uniqueEmail();
        createBusinessWithAdmin("Business A", adminAEmail);
        String adminBEmail = uniqueEmail();
        UUID tenantB = createBusinessWithAdmin("Business B", adminBEmail);
        String waitingEmail = uniqueEmail();
        UUID waitingInB = inviteAndGetMembershipId(signIn(adminBEmail), waitingEmail, adminRoleIdOf(tenantB));
        long versionBefore = versionOf(waitingInB);
        String bearerA = signIn(adminAEmail);

        MvcResult patch = patchMember(bearerA, waitingInB, "{\"status\":\"DISABLED\",\"version\":" + versionBefore + "}");
        MvcResult resend = postResend(bearerA, waitingInB);
        MvcResult revoke = deleteInvitation(bearerA, waitingInB);
        JsonNode listed = json(getMembers(bearerA));

        assertThat(patch.getResponse().getStatus()).isEqualTo(404);
        assertThat(resend.getResponse().getStatus()).isEqualTo(404);
        assertThat(revoke.getResponse().getStatus()).isEqualTo(404);
        assertThat(listed.size()).isEqualTo(1);
        assertThat(listed.get(0).get("email").asString()).isEqualTo(adminAEmail);
        assertThat(statusOf(waitingInB)).isEqualTo("INVITED");
        assertThat(versionOf(waitingInB)).isEqualTo(versionBefore);
        assertThat(recordingInvitationEmailSender.emailsTo(waitingEmail)).hasSize(1);
    }

    // An invite made by business A's Admin creates a membership in A, whatever the body says.
    @Test
    void invite_whenSent_landsInTheCallersBusiness() throws Exception {
        String adminAEmail = uniqueEmail();
        UUID tenantA = createBusinessWithAdmin("Lands A", adminAEmail);
        UUID tenantB = createBusinessWithAdmin("Lands B", uniqueEmail());
        String inviteeEmail = uniqueEmail();

        inviteAndGetMembershipId(signIn(adminAEmail), inviteeEmail, adminRoleIdOf(tenantA));

        assertThat(readSuperuserString("select count(*) from tenant_membership where tenant_id = ?", tenantA))
                .isEqualTo("2");
        assertThat(readSuperuserString("select count(*) from tenant_membership where tenant_id = ?", tenantB))
                .isEqualTo("1");
        assertThat(membershipIdOf(tenantA, inviteeEmail)).isNotNull();
    }
}
