package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.upcraft.crm.iam.support.AbstractAccessIntegrationTest;

/**
 * U-15 and U-19: the rules that must hold even for a writer that skips the application. The last-admin trigger is
 * proven with plain SQL (including a real two-connection race), and the runtime role has exactly the rights
 * ADR-0013 gives it.
 */
class MemberSchemaTest extends AbstractAccessIntegrationTest {

    private static final String LAST_ADMIN_MESSAGE = "a business must keep at least one active Admin";
    private static final String DEMOTE_SQL = "update tenant_membership set role_id = ? where id = ?";
    private static final long CONCURRENT_WAIT_SECONDS = 30;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // U-15: plain SQL cannot disable, demote, change the status of or soft-delete the last active Admin.
    @Test
    void trigger_whenLastAdminWouldGo_isRefusedForEveryWayOut() {
        UUID tenantId = createBusinessWithAdmin("Trigger Ltd", uniqueEmail());
        UUID salesRoleId = createRoleFixture(tenantId, "Sales");
        UUID adminMembershipId = UUID.fromString(readSuperuserString(
                "select id::text from tenant_membership where tenant_id = ?", tenantId));

        assertThatThrownBy(() -> executeSuperuserUpdate(
                "update tenant_membership set membership_status = 'DISABLED' where id = ?", adminMembershipId))
                .rootCause().hasMessageContaining(LAST_ADMIN_MESSAGE);
        assertThatThrownBy(() -> executeSuperuserUpdate(DEMOTE_SQL, salesRoleId, adminMembershipId))
                .rootCause().hasMessageContaining(LAST_ADMIN_MESSAGE);
        assertThatThrownBy(() -> executeSuperuserUpdate(
                "update tenant_membership set status = 9, deleted_at = now() where id = ?", adminMembershipId))
                .rootCause().hasMessageContaining(LAST_ADMIN_MESSAGE);
        assertThat(readSuperuserString("select membership_status from tenant_membership where id = ?",
                adminMembershipId)).isEqualTo("ACTIVE");
    }

    // U-15: with a second active Admin the first may be demoted; an INVITED Admin does not count.
    @Test
    void trigger_whenAnotherActiveAdminExists_allowsTheChange() {
        UUID tenantId = createBusinessWithAdmin("Trigger Two Ltd", uniqueEmail());
        UUID salesRoleId = createRoleFixture(tenantId, "Sales");
        UUID firstMembershipId = UUID.fromString(readSuperuserString(
                "select id::text from tenant_membership where tenant_id = ?", tenantId));
        UUID invitedUserId = createUserFixture(uniqueEmail(), PASSWORD);
        createMembershipFixtureWithStatus(tenantId, invitedUserId, "INVITED");

        assertThatThrownBy(() -> executeSuperuserUpdate(DEMOTE_SQL, salesRoleId, firstMembershipId))
                .rootCause().hasMessageContaining(LAST_ADMIN_MESSAGE);

        createMemberFixture(tenantId, adminRoleIdOf(tenantId), uniqueEmail());
        executeSuperuserUpdate(DEMOTE_SQL, salesRoleId, firstMembershipId);

        assertThat(readSuperuserString("select role_id::text from tenant_membership where id = ?",
                firstMembershipId)).isEqualTo(salesRoleId.toString());
    }

    // U-15 / U-14: two connections demote the two Admins at once; the role-row lock makes the second wait, see the
    // first change, and be refused. Without the lock both would pass and the business would have no Admin.
    @Test
    void trigger_whenTwoConnectionsDemoteTheTwoAdminsAtOnce_secondIsRefused() throws Exception {
        UUID tenantId = createBusinessWithAdmin("Race Ltd", uniqueEmail());
        createMemberFixture(tenantId, adminRoleIdOf(tenantId), uniqueEmail());
        UUID salesRoleId = createRoleFixture(tenantId, "Sales");
        UUID firstMembershipId = UUID.fromString(readSuperuserString(
                "select id::text from tenant_membership where tenant_id = ? order by created_at, id limit 1",
                tenantId));
        UUID secondMembershipId = UUID.fromString(readSuperuserString(
                "select id::text from tenant_membership where tenant_id = ? and id <> ?", tenantId,
                firstMembershipId));
        ExecutorService executorService = Executors.newSingleThreadExecutor();
        try (Connection firstConnection = openSuperuserConnection();
                Connection secondConnection = openSuperuserConnection()) {
            firstConnection.setAutoCommit(false);
            secondConnection.setAutoCommit(false);
            runUpdate(firstConnection, salesRoleId, firstMembershipId);

            Future<Void> secondDemotion = executorService.submit(() -> {
                runUpdate(secondConnection, salesRoleId, secondMembershipId);
                return null;
            });
            assertThatThrownBy(() -> secondDemotion.get(1, TimeUnit.SECONDS))
                    .isInstanceOf(TimeoutException.class);
            firstConnection.commit();

            assertThatThrownBy(() -> secondDemotion.get(CONCURRENT_WAIT_SECONDS, TimeUnit.SECONDS))
                    .isInstanceOf(ExecutionException.class).rootCause().hasMessageContaining(LAST_ADMIN_MESSAGE);
            secondConnection.rollback();
        } finally {
            executorService.shutdownNow();
        }
        assertThat(readSuperuserString("select count(*) from tenant_membership where tenant_id = ? "
                + "and role_id = ? and membership_status = 'ACTIVE'", tenantId, adminRoleIdOf(tenantId)))
                .isEqualTo("1");
    }

    // U-19: the runtime role may change role, status and the audit columns of a membership, but never which
    // business or account it belongs to, and may not insert into app_user directly.
    @Test
    void runtimeRole_whenMembershipAndAccountGrantsAreChecked_hasOnlyWhatItNeeds() {
        assertThat(hasColumnPrivilege("tenant_membership", "role_id", "UPDATE")).isTrue();
        assertThat(hasColumnPrivilege("tenant_membership", "membership_status", "UPDATE")).isTrue();
        assertThat(hasColumnPrivilege("tenant_membership", "last_login_at", "UPDATE")).isTrue();
        assertThat(hasColumnPrivilege("tenant_membership", "tenant_id", "UPDATE")).isFalse();
        assertThat(hasColumnPrivilege("tenant_membership", "user_id", "UPDATE")).isFalse();
        assertThat(hasPrivilege("tenant_membership", "DELETE")).isFalse();
        assertThat(hasPrivilege("app_user", "INSERT")).isFalse();
    }

    // U-19: the account-creation function refuses to run when no business is bound to the transaction.
    @Test
    void createInvitedAccount_whenNoBusinessIsBound_isRefused() {
        assertThatThrownBy(() -> jdbcTemplate.queryForList(
                "select * from create_invited_account(?, ?, ?)", UUID.randomUUID(), uniqueEmail(), "Nobody"))
                .rootCause().hasMessageContaining("needs a business bound");
    }

    /**
     * Demotes one membership on the given connection without committing.
     */
    private void runUpdate(Connection connection, UUID roleId, UUID membershipId) throws SQLException {
        try (PreparedStatement updateStatement = connection.prepareStatement(DEMOTE_SQL)) {
            updateStatement.setObject(1, roleId);
            updateStatement.setObject(2, membershipId);
            updateStatement.executeUpdate();
        }
    }

    /**
     * Asks the database whether the application's role holds a table privilege.
     */
    private boolean hasPrivilege(String tableName, String privilege) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "select has_table_privilege(current_user, ?, ?)", Boolean.class, tableName, privilege));
    }

    /**
     * Asks the database whether the application's role holds a column privilege.
     */
    private boolean hasColumnPrivilege(String tableName, String columnName, String privilege) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "select has_column_privilege(current_user, ?, ?, ?)", Boolean.class, tableName, columnName,
                privilege));
    }
}
