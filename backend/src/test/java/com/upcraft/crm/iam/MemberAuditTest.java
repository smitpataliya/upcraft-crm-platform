package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.upcraft.crm.common.util.TokenHasher;
import com.upcraft.crm.iam.model.ProvisionBusinessRequest;
import com.upcraft.crm.iam.model.ProvisionedBusiness;
import com.upcraft.crm.iam.service.ProvisioningService;
import com.upcraft.crm.iam.support.AbstractMemberIntegrationTest;

/**
 * U-20: every member action leaves one audit row with the right action, actor and entity, no audit row holds an email
 * address or a token, and no token or address reaches the log. Also reads back the provisioning, re-invite and
 * acceptance rows, which the access-matrix step wrote but did not read back.
 */
@ExtendWith(OutputCaptureExtension.class)
class MemberAuditTest extends AbstractMemberIntegrationTest {

    @Autowired
    private ProvisioningService provisioningService;

    // Each action: one row, written by the Admin, about the member's membership; ids only.
    @Test
    void everyMemberAction_isAuditedWithActorAndEntity_andNothingSecretIsStoredOrLogged(CapturedOutput capturedOutput)
            throws Exception {
        String adminEmail = uniqueEmail();
        UUID tenantId = createBusinessWithAdmin("Audit Ltd", adminEmail);
        UUID adminUserId = UUID.fromString(readSuperuserString("select id::text from app_user where email = ?",
                adminEmail));
        UUID readerRoleId = createRoleFixture(tenantId, "Reader");
        String inviteeEmail = uniqueEmail();
        String bearer = signIn(adminEmail);

        UUID membershipId = inviteAndGetMembershipId(bearer, inviteeEmail, readerRoleId);
        String firstToken = latestTokenSentTo(inviteeEmail);
        backdateInvitations(membershipId);
        postResend(bearer, membershipId);
        String secondToken = latestTokenSentTo(inviteeEmail);
        assertThat(acceptWithPassword(secondToken)).isEqualTo(204);
        patchMember(bearer, membershipId, "{\"roleId\":\"" + adminRoleIdOf(tenantId) + "\",\"version\":"
                + versionOf(membershipId) + "}");
        patchMember(bearer, membershipId, "{\"status\":\"DISABLED\",\"version\":" + versionOf(membershipId) + "}");
        patchMember(bearer, membershipId, "{\"status\":\"ACTIVE\",\"version\":" + versionOf(membershipId) + "}");
        String revokedEmail = uniqueEmail();
        UUID revokedMembershipId = inviteAndGetMembershipId(bearer, revokedEmail, readerRoleId);
        deleteInvitation(bearer, revokedMembershipId);

        for (String action : new String[] {"MEMBER_INVITED", "MEMBER_INVITATION_RESENT", "MEMBER_ROLE_CHANGED",
                "MEMBER_DISABLED", "MEMBER_ENABLED", "MEMBER_INVITATION_REVOKED"}) {
            assertThat(countAudit(tenantId, action)).as(action).isGreaterThanOrEqualTo(1);
        }
        assertThat(readSuperuserString("select count(*) from audit_log where tenant_id = ? "
                + "and action in ('MEMBER_INVITED','MEMBER_INVITATION_RESENT','MEMBER_ROLE_CHANGED','MEMBER_DISABLED',"
                + "'MEMBER_ENABLED','MEMBER_INVITATION_REVOKED') and actor_user_id = ? and entity_type = 'MEMBERSHIP' "
                + "and entity_id is not null", tenantId, adminUserId)).isEqualTo("7");
        assertThat(readSuperuserString("select count(*) from audit_log where tenant_id = ? "
                + "and action = 'MEMBER_ROLE_CHANGED' and entity_id = ?", tenantId, membershipId)).isEqualTo("1");
        String everyAuditRow = readSuperuserString("select coalesce(string_agg(changes::text || action, ' '), '') "
                + "from audit_log where tenant_id = ?", tenantId);
        assertThat(everyAuditRow).doesNotContain("@").doesNotContain(firstToken).doesNotContain(secondToken)
                .doesNotContain(TokenHasher.sha256Hex(firstToken)).doesNotContain(inviteeEmail);
        assertThat(capturedOutput.getAll()).doesNotContain(firstToken).doesNotContain(secondToken)
                .doesNotContain(inviteeEmail).doesNotContain(revokedEmail).doesNotContain("crm.example.test/accept#");
    }

    // Gap from the access-matrix step: provisioning, re-invite and acceptance rows are read back.
    @Test
    void provisioningReinviteAndAcceptance_areAuditedWithoutSecrets() throws Exception {
        String buyerEmail = uniqueEmail();
        String businessSlug = "audit-" + UUID.randomUUID().toString().substring(0, 8);
        ProvisionedBusiness firstInvitation = provisioningService.provisionBusiness(
                new ProvisionBusinessRequest("Audit Read Back Ltd", businessSlug, "Audit Buyer", buyerEmail));
        ProvisionedBusiness secondInvitation = provisioningService.reinviteBuyer(businessSlug);
        UUID tenantId = firstInvitation.tenantId();

        assertThat(acceptWithPassword(secondInvitation.invitationToken())).isEqualTo(204);

        for (String action : new String[] {"BUSINESS_PROVISIONED", "INVITATION_RENEWED", "INVITATION_ACCEPTED"}) {
            assertThat(countAudit(tenantId, action)).as(action).isEqualTo(1);
        }
        String everyAuditRow = readSuperuserString("select coalesce(string_agg(changes::text || action, ' '), '') "
                + "from audit_log where tenant_id = ?", tenantId);
        assertThat(everyAuditRow).doesNotContain("@").doesNotContain(firstInvitation.invitationToken())
                .doesNotContain(secondInvitation.invitationToken()).doesNotContain(buyerEmail);
    }
}
