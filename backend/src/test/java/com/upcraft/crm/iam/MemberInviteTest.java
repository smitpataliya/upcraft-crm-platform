package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.common.util.TokenHasher;
import com.upcraft.crm.iam.support.AbstractMemberIntegrationTest;
import com.upcraft.crm.iam.support.RecordingInvitationEmailSender;

/**
 * U-1 to U-4, U-7 and U-17: inviting a person, from the Admin's side, through the real login, method security,
 * database role and a recording mail sender.
 */
class MemberInviteTest extends AbstractMemberIntegrationTest {

    // U-1: a new email becomes an INVITED member; only the token hash is stored; the email holds the accept link.
    @Test
    void invite_whenNewEmail_createsInvitedMemberAndSendsAcceptLink() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Invite Ltd", adminEmail);
        UUID roleId = createRoleFixture(tenantId, "Sales");
        String inviteeEmail = uniqueEmail();

        MvcResult invitedResult = postInvite(signIn(adminEmail), inviteeEmail, roleId);

        assertThat(invitedResult.getResponse().getStatus()).isEqualTo(201);
        assertThat(invitedResult.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("no-store");
        JsonNode body = json(invitedResult);
        assertThat(body.get("invitationEmailSent").asBoolean()).isTrue();
        assertThat(body.get("member").get("status").asString()).isEqualTo("INVITED");
        assertThat(body.get("member").get("roleId").asString()).isEqualTo(roleId.toString());
        assertThat(body.get("member").get("roleName").asString()).isEqualTo("Sales");
        UUID membershipId = UUID.fromString(body.get("member").get("id").asString());
        assertThat(statusOf(membershipId)).isEqualTo("INVITED");
        assertThat(readSuperuserString("select account_status from app_user where email = ?", inviteeEmail))
                .isEqualTo("INVITED");

        String token = latestTokenSentTo(inviteeEmail);
        assertThat(recordingInvitationEmailSender.latestTo(inviteeEmail).link())
                .startsWith("https://crm.example.test/accept#");
        assertThat(recordingInvitationEmailSender.latestTo(inviteeEmail).existingAccount()).isFalse();
        String storedHash = readSuperuserString("select token_hash from invitation where membership_id = ?",
                membershipId);
        assertThat(storedHash).isEqualTo(TokenHasher.sha256Hex(token)).isNotEqualTo(token);
        assertThat(countAudit(tenantId, "MEMBER_INVITED")).isEqualTo(1);
    }

    // U-2: an email that already has an ACTIVE account elsewhere is invited the same way; no second account.
    @Test
    void invite_whenEmailHasAccountElsewhere_getsSignInLinkAndNoSecondAccount() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Invite Existing Ltd", adminEmail);
        String existingEmail = uniqueEmail();
        UUID otherTenantId = createBusinessWithAdmin("Other Ltd", existingEmail);

        MvcResult invitedResult = postInvite(signIn(adminEmail), existingEmail, adminRoleIdOf(tenantId));

        assertThat(invitedResult.getResponse().getStatus()).isEqualTo(201);
        assertThat(readSuperuserString("select count(*) from app_user where email = ?", existingEmail))
                .isEqualTo("1");
        assertThat(recordingInvitationEmailSender.latestTo(existingEmail).existingAccount()).isTrue();
        assertThat(recordingInvitationEmailSender.latestTo(existingEmail).link())
                .startsWith("https://crm.example.test/join#");
        assertThat(readSuperuserString("select count(*) from tenant_membership where tenant_id = ?", otherTenantId))
                .isEqualTo("1");
        assertThat(readSuperuserString("select account_status from app_user where email = ?", existingEmail))
                .isEqualTo("ACTIVE");
    }

    // U-3: the answer for a new and for an existing account has the same status and the same fields.
    @Test
    void invite_responseDoesNotRevealExistingAccount() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Same Shape Ltd", adminEmail);
        UUID roleId = createRoleFixture(tenantId, "Reader");
        String existingEmail = uniqueEmail();
        createBusinessWithAdmin("Elsewhere Ltd", existingEmail);
        String bearer = signIn(adminEmail);

        MvcResult newAccountResult = postInvite(bearer, uniqueEmail(), roleId);
        MvcResult existingAccountResult = postInvite(bearer, existingEmail, roleId);

        assertThat(newAccountResult.getResponse().getStatus())
                .isEqualTo(existingAccountResult.getResponse().getStatus()).isEqualTo(201);
        assertThat(fieldNames(json(newAccountResult))).isEqualTo(fieldNames(json(existingAccountResult)));
        assertThat(fieldNames(json(newAccountResult).get("member")))
                .isEqualTo(fieldNames(json(existingAccountResult).get("member")));
        assertThat(json(existingAccountResult).get("member").get("fullName").isNull()).isTrue();
        assertThat(existingAccountResult.getResponse().getContentAsString()).doesNotContain("Test " + existingEmail);
    }

    // U-4: a person already in this business, in any status and any letter case, is a 409 and nothing changes.
    @Test
    void invite_whenAlreadyMember_isConflictAndChangesNothing() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Duplicate Ltd", adminEmail);
        UUID roleId = createRoleFixture(tenantId, "Ordinary");
        String memberEmail = uniqueEmail();
        createMemberFixture(tenantId, roleId, memberEmail);
        String bearer = signIn(adminEmail);

        MvcResult activeResult = postInvite(bearer, memberEmail.toUpperCase(), roleId);
        String waitingEmail = uniqueEmail();
        postInvite(bearer, waitingEmail, roleId);
        MvcResult waitingResult = postInvite(bearer, waitingEmail, roleId);

        assertThat(activeResult.getResponse().getStatus()).isEqualTo(409);
        assertThat(json(activeResult).get("code").asString()).isEqualTo("MEMBER_ALREADY_EXISTS");
        assertThat(waitingResult.getResponse().getStatus()).isEqualTo(409);
        assertThat(readSuperuserString("select count(*) from tenant_membership where tenant_id = ?", tenantId))
                .isEqualTo("3");
        assertThat(recordingInvitationEmailSender.emailsTo(memberEmail)).isEmpty();
        assertThat(recordingInvitationEmailSender.emailsTo(waitingEmail)).hasSize(1);
    }

    // U-7: an unknown role, another business's role and an invalid body are refused and store nothing.
    @Test
    void invite_whenRoleNotUsableOrBodyInvalid_isRefusedAndStoresNothing() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Bad Role Ltd", adminEmail);
        UUID foreignRoleId = createRoleFixture(createTenantFixture("Foreign Ltd"), "Foreign");
        String bearer = signIn(adminEmail);
        String inviteeEmail = uniqueEmail();

        MvcResult unknownRole = postInvite(bearer, inviteeEmail, UUID.randomUUID());
        MvcResult foreignRole = postInvite(bearer, inviteeEmail, foreignRoleId);
        MvcResult badEmail = postInvite(bearer, "not-an-email", adminRoleIdOf(tenantId));

        assertThat(unknownRole.getResponse().getStatus()).isEqualTo(404);
        assertThat(foreignRole.getResponse().getStatus()).isEqualTo(404);
        assertThat(badEmail.getResponse().getStatus()).isEqualTo(400);
        assertThat(readSuperuserString("select count(*) from app_user where email = ?", inviteeEmail))
                .isEqualTo("0");
        assertThat(readSuperuserString("select count(*) from tenant_membership where tenant_id = ?", tenantId))
                .isEqualTo("1");
    }

    // U-17: a failing mail server leaves the invitation in place, says so, and a resend later works.
    @Test
    void invite_whenEmailFails_stillCreatesMemberAndReportsNotSent() throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Mail Down Ltd", adminEmail);
        UUID roleId = createRoleFixture(tenantId, "Sales");
        String inviteeEmail = uniqueEmail();
        String bearer = signIn(adminEmail);
        recordingInvitationEmailSender.failNextSend();

        MvcResult invitedResult = postInvite(bearer, inviteeEmail, roleId);

        assertThat(invitedResult.getResponse().getStatus()).isEqualTo(201);
        assertThat(json(invitedResult).get("invitationEmailSent").asBoolean()).isFalse();
        UUID membershipId = UUID.fromString(json(invitedResult).get("member").get("id").asString());
        assertThat(statusOf(membershipId)).isEqualTo("INVITED");
        assertThat(readSuperuserString("select count(*) from invitation where membership_id = ?", membershipId))
                .isEqualTo("1");

        backdateInvitations(membershipId);
        MvcResult resentResult = postResend(bearer, membershipId);

        assertThat(resentResult.getResponse().getStatus()).isEqualTo(200);
        assertThat(json(resentResult).get("invitationEmailSent").asBoolean()).isTrue();
        assertThat(RecordingInvitationEmailSender.tokenOf(recordingInvitationEmailSender.latestTo(inviteeEmail)))
                .isNotBlank();
    }

    /**
     * Lists the field names of a JSON object, in order.
     */
    private List<String> fieldNames(JsonNode objectNode) {
        return new ArrayList<>(objectNode.propertyNames());
    }
}
