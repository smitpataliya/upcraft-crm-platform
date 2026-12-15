package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.upcraft.crm.platform.tenancy.AbstractTenancyIntegrationTest;

/**
 * L-8: membership rows are protected by Row-Level Security. With no business bound the runtime role
 * sees nothing; the lookup function shows exactly one user's businesses and leaves nothing behind in
 * the transaction; a bound business sees only its own rows.
 */
class MembershipIsolationTest extends AbstractTenancyIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // Without a tenant, a plain query on tenant_membership returns no rows.
    @Test
    void membershipTable_whenNoTenantBound_returnsNoRows() {
        createMembershipFixture(createTenantFixture("Hidden"), createUserFixture(emailOf(), "pw-pw-pw-pw-1"));

        Integer visibleRows = transactionTemplate.execute(transactionStatus ->
                jdbcTemplate.queryForObject("select count(*) from tenant_membership", Integer.class));

        assertThat(visibleRows).isZero();
    }

    // The function returns only the asked user's businesses and clears its setting before returning.
    @Test
    void findActiveMemberships_whenCalled_returnsOnlyThatUsersBusinessesAndLeavesNoSetting() {
        UUID firstUserId = createUserFixture(emailOf(), "pw-pw-pw-pw-1");
        UUID secondUserId = createUserFixture(emailOf(), "pw-pw-pw-pw-2");
        UUID firstTenantId = createTenantFixture("First");
        UUID secondTenantId = createTenantFixture("Second");
        createMembershipFixture(firstTenantId, firstUserId);
        createMembershipFixture(secondTenantId, secondUserId);

        List<UUID> functionResult = transactionTemplate.execute(transactionStatus -> {
            List<UUID> foundTenantIds = jdbcTemplate.queryForList(
                    "select tenant_id from find_active_memberships(?)", UUID.class, firstUserId);
            Integer rowsAfterFunction = jdbcTemplate.queryForObject(
                    "select count(*) from tenant_membership", Integer.class);
            assertThat(rowsAfterFunction).as("setting must be cleared after the function").isZero();
            return foundTenantIds;
        });

        assertThat(functionResult).containsExactly(firstTenantId);
    }

    // A bound business sees only its own memberships, even though other businesses have rows.
    @Test
    void membershipTable_whenTenantBound_returnsOnlyThatTenantsRows() {
        UUID firstTenantId = createTenantFixture("Visible");
        UUID secondTenantId = createTenantFixture("Other");
        createMembershipFixture(firstTenantId, createUserFixture(emailOf(), "pw-pw-pw-pw-1"));
        createMembershipFixture(secondTenantId, createUserFixture(emailOf(), "pw-pw-pw-pw-2"));

        List<UUID> visibleTenantIds = callAsTenant(firstTenantId, () ->
                jdbcTemplate.queryForList("select distinct tenant_id from tenant_membership", UUID.class));

        assertThat(visibleTenantIds).containsExactly(firstTenantId);
    }

    // P-8: a membership that is still INVITED or was DISABLED is not an active business, so nobody can sign in through it.
    @Test
    void findActiveMemberships_whenMembershipIsInvitedOrDisabled_listsNothing() {
        UUID invitedUserId = createUserFixture(emailOf(), "pw-pw-pw-pw-1");
        UUID disabledUserId = createUserFixture(emailOf(), "pw-pw-pw-pw-2");
        createMembershipFixtureWithStatus(createTenantFixture("Not Yet"), invitedUserId, "INVITED");
        createMembershipFixtureWithStatus(createTenantFixture("Switched Off"), disabledUserId, "DISABLED");

        List<UUID> invitedResult = transactionTemplate.execute(transactionStatus -> jdbcTemplate.queryForList(
                "select tenant_id from find_active_memberships(?)", UUID.class, invitedUserId));
        List<UUID> disabledResult = transactionTemplate.execute(transactionStatus -> jdbcTemplate.queryForList(
                "select tenant_id from find_active_memberships(?)", UUID.class, disabledUserId));

        assertThat(invitedResult).isEmpty();
        assertThat(disabledResult).isEmpty();
    }

    private String emailOf() {
        return "member-" + UUID.randomUUID() + "@example.test";
    }
}
