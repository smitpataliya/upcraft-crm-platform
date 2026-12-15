package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import jakarta.validation.ConstraintViolationException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.common.util.TokenHasher;
import com.upcraft.crm.iam.model.ProvisionBusinessRequest;
import com.upcraft.crm.iam.model.ProvisionedBusiness;
import com.upcraft.crm.iam.service.ProvisioningService;
import com.upcraft.crm.platform.tenancy.AbstractTenancyIntegrationTest;

/**
 * Provisioning contract tests (docs/plans/15-12-2026 - upcraft-crm-platform_iam-provisioning_plan.md,
 * P-1 to P-3 and P-10): the service creates a business and its Admin in one transaction against a real
 * PostgreSQL database that the application reaches as the non-owner role.
 */
class ProvisioningServiceTest extends AbstractTenancyIntegrationTest {

    @Autowired
    private ProvisioningService provisioningService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // P-1: one call creates the business, the ADMIN role, the INVITED account and membership, and a hashed invitation.
    @Test
    void provision_whenNewBuyer_createsEverythingInOneStep() {
        String buyerEmail = uniqueEmail();
        String businessSlug = uniqueSlug();

        ProvisionedBusiness provisionedBusiness = provisioningService.provisionBusiness(
                new ProvisionBusinessRequest("Fresh Foods Ltd", businessSlug, "Asha Buyer", buyerEmail));

        UUID tenantId = provisionedBusiness.tenantId();
        assertThat(readSuperuserString("select slug from tenant where id = ?", tenantId)).isEqualTo(businessSlug);
        assertThat(readSuperuserString("select lifecycle_status from tenant where id = ?", tenantId)).isEqualTo("TRIAL");
        assertThat(readSuperuserString("select name || '|' || is_system from role where tenant_id = ?", tenantId))
                .isEqualTo("ADMIN|true");
        assertThat(readSuperuserString("select account_status || '|' || (password_hash is null) "
                + "from app_user where id = ?", provisionedBusiness.userId())).isEqualTo("INVITED|true");
        assertThat(readSuperuserString("select email from app_user where id = ?", provisionedBusiness.userId()))
                .isEqualTo(buyerEmail);
        assertThat(readSuperuserString("select m.membership_status || '|' || (m.role_id = r.id) "
                + "from tenant_membership m join role r on r.tenant_id = m.tenant_id where m.id = ?",
                provisionedBusiness.membershipId())).isEqualTo("INVITED|true");
        assertThat(readSuperuserString("select token_hash from invitation where tenant_id = ?", tenantId))
                .isEqualTo(TokenHasher.sha256Hex(provisionedBusiness.invitationToken()))
                .doesNotContain(provisionedBusiness.invitationToken());
        assertThat(readSuperuserString("select (accepted_at is null and revoked_at is null "
                + "and expires_at > now() + interval '2 days' and expires_at <= now() + interval '3 days')::text "
                + "from invitation where tenant_id = ?", tenantId)).isEqualTo("true");
        assertThat(provisionedBusiness.toString()).doesNotContain(provisionedBusiness.invitationToken());
    }

    // P-1: without a given address the business address is made from the name.
    @Test
    void provision_whenNoSlugGiven_derivesItFromTheName() {
        String uniquePart = UUID.randomUUID().toString().substring(0, 8);

        ProvisionedBusiness provisionedBusiness = provisioningService.provisionBusiness(
                new ProvisionBusinessRequest("  Sharma & Sons (Pune) " + uniquePart + "  ", null, "Ravi Sharma",
                        uniqueEmail()));

        assertThat(readSuperuserString("select slug from tenant where id = ?", provisionedBusiness.tenantId()))
                .isEqualTo("sharma-sons-pune-" + uniquePart);
    }

    // P-2: an email that already has an account is refused, in any letter case, and nothing is left behind.
    @Test
    void provision_whenEmailExists_refusesAndLeavesNothing() {
        String buyerEmail = uniqueEmail();
        provisioningService.provisionBusiness(
                new ProvisionBusinessRequest("First Co", uniqueSlug(), "First Buyer", buyerEmail));
        String secondSlug = uniqueSlug();

        assertThatThrownBy(() -> provisioningService.provisionBusiness(
                new ProvisionBusinessRequest("Second Co", secondSlug, "Second Buyer", buyerEmail.toUpperCase())))
                .isInstanceOfSatisfying(ConflictException.class, conflict ->
                        assertThat(conflict.getErrorCode()).isEqualTo(ErrorCode.EMAIL_ALREADY_REGISTERED));

        assertThat(readSuperuserString("select count(*)::text from tenant where slug = ?", secondSlug)).isEqualTo("0");
        assertThat(readSuperuserString("select count(*)::text from app_user where lower(email) = ?", buyerEmail))
                .isEqualTo("1");
    }

    // P-2: a business address that is already used is refused and the buyer account is not created.
    @Test
    void provision_whenSlugTaken_refusesAndCreatesNoAccount() {
        String takenSlug = uniqueSlug();
        provisioningService.provisionBusiness(
                new ProvisionBusinessRequest("Taken Co", takenSlug, "First Buyer", uniqueEmail()));
        String secondEmail = uniqueEmail();

        assertThatThrownBy(() -> provisioningService.provisionBusiness(
                new ProvisionBusinessRequest("Other Co", takenSlug, "Second Buyer", secondEmail)))
                .isInstanceOfSatisfying(ConflictException.class, conflict ->
                        assertThat(conflict.getErrorCode()).isEqualTo(ErrorCode.SLUG_ALREADY_TAKEN));

        assertThat(readSuperuserString("select count(*)::text from app_user where lower(email) = ?", secondEmail))
                .isEqualTo("0");
    }

    // Invalid input is refused before anything is written.
    @Test
    void provision_whenInputInvalid_isRefusedWithTheFieldProblems() {
        assertThatThrownBy(() -> provisioningService.provisionBusiness(
                new ProvisionBusinessRequest(" ", "Bad Slug!", "Someone", "not-an-email")))
                .isInstanceOf(ConstraintViolationException.class)
                .satisfies(violation -> assertThat(((ConstraintViolationException) violation).getConstraintViolations())
                        .hasSize(3));
    }

    // P-3: when a later write fails after the business row was written, the whole transaction is rolled back.
    @Test
    void provision_whenLaterStepFails_rollsBackTheBusiness() {
        String buyerEmail = uniqueEmail();
        String businessSlug = uniqueSlug();
        executeSuperuserUpdate("create function test_fail_invitation_insert() returns trigger language plpgsql as $$ "
                + "begin raise exception 'forced failure for the rollback test'; end $$");
        executeSuperuserUpdate("create trigger test_fail_invitation_insert before insert on invitation "
                + "for each row execute function test_fail_invitation_insert()");
        try {
            assertThatThrownBy(() -> provisioningService.provisionBusiness(
                    new ProvisionBusinessRequest("Doomed Co", businessSlug, "Doomed Buyer", buyerEmail)))
                    .isInstanceOf(RuntimeException.class);
        } finally {
            executeSuperuserUpdate("drop trigger test_fail_invitation_insert on invitation");
            executeSuperuserUpdate("drop function test_fail_invitation_insert()");
        }

        assertThat(readSuperuserString("select count(*)::text from tenant where slug = ?", businessSlug)).isEqualTo("0");
        assertThat(readSuperuserString("select count(*)::text from app_user where lower(email) = ?", buyerEmail))
                .isEqualTo("0");
        assertThat(readSuperuserString("select count(*)::text from role r join tenant t on t.id = r.tenant_id "
                + "where t.slug = ?", businessSlug)).isEqualTo("0");
    }

    // Review finding 1: a re-invite revokes the open invitation and issues one new hashed invitation.
    @Test
    void reinvite_whenAdminHasNotAccepted_revokesOldAndIssuesNewInvitation() {
        String businessSlug = uniqueSlug();
        ProvisionedBusiness firstInvitation = provisioningService.provisionBusiness(
                new ProvisionBusinessRequest("Lost Link Co", businessSlug, "Lost Buyer", uniqueEmail()));

        ProvisionedBusiness secondInvitation = provisioningService.reinviteBuyer(businessSlug.toUpperCase());

        assertThat(secondInvitation.tenantId()).isEqualTo(firstInvitation.tenantId());
        assertThat(secondInvitation.userId()).isEqualTo(firstInvitation.userId());
        assertThat(secondInvitation.membershipId()).isEqualTo(firstInvitation.membershipId());
        assertThat(secondInvitation.invitationToken()).isNotEqualTo(firstInvitation.invitationToken());
        assertThat(readSuperuserString("select count(*)::text from invitation where tenant_id = ?",
                firstInvitation.tenantId())).isEqualTo("2");
        assertThat(readSuperuserString("select (revoked_at is not null)::text from invitation where token_hash = ?",
                TokenHasher.sha256Hex(firstInvitation.invitationToken()))).isEqualTo("true");
        assertThat(readSuperuserString("select (revoked_at is null and accepted_at is null)::text "
                + "from invitation where token_hash = ?",
                TokenHasher.sha256Hex(secondInvitation.invitationToken()))).isEqualTo("true");
        assertThat(secondInvitation.toString()).doesNotContain(secondInvitation.invitationToken());
    }

    // Review finding 1: nothing to renew (unknown business, or the Admin already accepted) is refused and changes nothing.
    @Test
    void reinvite_whenNoAdminIsWaiting_isRefusedAndChangesNothing() {
        assertThatThrownBy(() -> provisioningService.reinviteBuyer(uniqueSlug()))
                .isInstanceOfSatisfying(ConflictException.class, conflict ->
                        assertThat(conflict.getErrorCode()).isEqualTo(ErrorCode.NO_PENDING_INVITATION));
        String businessSlug = uniqueSlug();
        ProvisionedBusiness provisionedBusiness = provisioningService.provisionBusiness(
                new ProvisionBusinessRequest("Done Co", businessSlug, "Done Buyer", uniqueEmail()));
        executeSuperuserUpdate("update tenant_membership set membership_status = 'ACTIVE' where id = ?",
                provisionedBusiness.membershipId());

        assertThatThrownBy(() -> provisioningService.reinviteBuyer(businessSlug))
                .isInstanceOfSatisfying(ConflictException.class, conflict ->
                        assertThat(conflict.getErrorCode()).isEqualTo(ErrorCode.NO_PENDING_INVITATION));

        assertThat(readSuperuserString("select count(*)::text from invitation where tenant_id = ?",
                provisionedBusiness.tenantId())).isEqualTo("1");
    }

    // P-10: a business sees only its own roles and invitations, and a request with no business sees none.
    @Test
    void roles_areInvisibleToOtherBusinesses() {
        ProvisionedBusiness firstBusiness = provisioningService.provisionBusiness(
                new ProvisionBusinessRequest("Visible Co", uniqueSlug(), "First Buyer", uniqueEmail()));
        ProvisionedBusiness secondBusiness = provisioningService.provisionBusiness(
                new ProvisionBusinessRequest("Hidden Co", uniqueSlug(), "Second Buyer", uniqueEmail()));

        List<UUID> rolesSeenByFirst = callAsTenant(firstBusiness.tenantId(),
                () -> jdbcTemplate.queryForList("select distinct tenant_id from role", UUID.class));
        List<UUID> invitationsSeenByFirst = callAsTenant(firstBusiness.tenantId(),
                () -> jdbcTemplate.queryForList("select distinct tenant_id from invitation", UUID.class));
        Integer rolesSeenWithNoBusiness = transactionTemplate.execute(transactionStatus ->
                jdbcTemplate.queryForObject("select count(*) from role", Integer.class));
        Integer invitationsSeenWithNoBusiness = transactionTemplate.execute(transactionStatus ->
                jdbcTemplate.queryForObject("select count(*) from invitation", Integer.class));

        assertThat(rolesSeenByFirst).containsExactly(firstBusiness.tenantId()).doesNotContain(secondBusiness.tenantId());
        assertThat(invitationsSeenByFirst).containsExactly(firstBusiness.tenantId());
        assertThat(rolesSeenWithNoBusiness).isZero();
        assertThat(invitationsSeenWithNoBusiness).isZero();
    }

    /**
     * Returns an email nobody else in the shared test database uses.
     */
    private String uniqueEmail() {
        return "buyer-" + UUID.randomUUID() + "@example.test";
    }

    /**
     * Returns a business address nobody else in the shared test database uses.
     */
    private String uniqueSlug() {
        return "biz-" + UUID.randomUUID().toString().substring(0, 18);
    }
}
