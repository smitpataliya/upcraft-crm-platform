package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.upcraft.crm.iam.support.AbstractAccessIntegrationTest;

/**
 * A-9 and A-15: the rules that must hold even for a writer that skips the application, proven with plain SQL as
 * the database owner (the strongest writer there is): write needs read, an admin-only page can only belong to the
 * system role, two rows for one page are impossible, a matrix row cannot point at another business's role; and the
 * runtime role has exactly the rights ADR-0012 gives it, none to change or delete the audit log.
 */
class AccessMatrixSchemaTest extends AbstractAccessIntegrationTest {

    private static final String INSERT_ROW_SQL = "insert into role_page_access (id, tenant_id, role_id, page_code, "
            + "can_read, can_write) values (?, ?, ?, ?, ?, ?)";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // Write without read is impossible at the database.
    @Test
    void matrixRow_whenWriteWithoutRead_isRefusedByTheDatabase() {
        UUID tenantId = createTenantFixture("Schema A");
        UUID roleId = createRoleFixture(tenantId, "Ordinary");

        assertThatThrownBy(() -> executeSuperuserUpdate(INSERT_ROW_SQL, UUID.randomUUID(), tenantId, roleId,
                "LEADS", false, true))
                .rootCause().hasMessageContaining("ck_role_page_access_write_needs_read");
    }

    // An admin-only page cannot be given to an ordinary role, on insert or by update, even by the owner.
    @Test
    void matrixRow_whenAdminOnlyPageGoesToOrdinaryRole_isRefusedByTheTrigger() {
        UUID tenantId = createTenantFixture("Schema B");
        UUID roleId = createRoleFixture(tenantId, "Ordinary");
        grantFixture(tenantId, roleId, "USERS", false, false);

        assertThatThrownBy(() -> grantFixture(tenantId, roleId, "ROLES_AND_ACCESS", true, false))
                .rootCause().hasMessageContaining("can only be granted to the system role");
        assertThatThrownBy(() -> executeSuperuserUpdate(
                "update role_page_access set can_read = true where role_id = ? and page_code = 'USERS'", roleId))
                .rootCause().hasMessageContaining("can only be granted to the system role");
        assertThat(readSuperuserString("select can_read::text from role_page_access "
                + "where role_id = ? and page_code = 'USERS'", roleId)).isEqualTo("false");
    }

    // The same page is allowed for the system role, and an ordinary page for an ordinary role.
    @Test
    void matrixRow_whenAdminOnlyPageGoesToSystemRole_isAccepted() {
        UUID tenantId = createTenantFixture("Schema C");
        createMembershipFixture(tenantId, createUserFixture(uniqueEmail(), PASSWORD));
        UUID adminRoleId = adminRoleIdOf(tenantId);

        grantFixture(tenantId, adminRoleId, "USERS", true, true);

        assertThat(readSuperuserString("select count(*) from role_page_access where role_id = ?", adminRoleId))
                .isEqualTo("1");
    }

    // One row per role and page.
    @Test
    void matrixRow_whenPageListedTwiceForOneRole_isRefused() {
        UUID tenantId = createTenantFixture("Schema D");
        UUID roleId = createRoleFixture(tenantId, "Ordinary");
        grantFixture(tenantId, roleId, "LEADS", true, false);

        assertThatThrownBy(() -> grantFixture(tenantId, roleId, "LEADS", true, true))
                .rootCause().hasMessageContaining("uq_role_page_access");
    }

    // A matrix row of business A cannot point at a role of business B.
    @Test
    void matrixRow_whenRoleBelongsToAnotherBusiness_isRefused() {
        UUID businessA = createTenantFixture("Schema E1");
        UUID businessB = createTenantFixture("Schema E2");
        UUID roleOfB = createRoleFixture(businessB, "Foreign");

        assertThatThrownBy(() -> grantFixture(businessA, roleOfB, "LEADS", true, false))
                .rootCause().hasMessageContaining("fk_role_page_access_role");
    }

    // A page code that is not in the registry is refused.
    @Test
    void matrixRow_whenPageCodeIsUnknown_isRefused() {
        UUID tenantId = createTenantFixture("Schema F");
        UUID roleId = createRoleFixture(tenantId, "Ordinary");

        assertThatThrownBy(() -> grantFixture(tenantId, roleId, "NO_SUCH_PAGE", true, false))
                .rootCause().hasMessageContaining("page_code");
    }

    // A-15: the application's database role can add audit entries but never change or delete one.
    @Test
    void runtimeRole_whenAuditLogPrivilegesAreChecked_canOnlyReadAndAdd() {
        assertThat(hasPrivilege("audit_log", "SELECT")).isTrue();
        assertThat(hasPrivilege("audit_log", "INSERT")).isTrue();
        assertThat(hasPrivilege("audit_log", "UPDATE")).isFalse();
        assertThat(hasPrivilege("audit_log", "DELETE")).isFalse();
        assertThat(hasPrivilege("audit_log", "TRUNCATE")).isFalse();
    }

    // The registry is read-only for the application; a matrix row is never deleted, only switched off.
    @Test
    void runtimeRole_whenMatrixPrivilegesAreChecked_cannotDeleteOrEditTheRegistry() {
        assertThat(hasPrivilege("page", "SELECT")).isTrue();
        assertThat(hasPrivilege("page", "INSERT")).isFalse();
        assertThat(hasPrivilege("page", "UPDATE")).isFalse();
        assertThat(hasPrivilege("page", "DELETE")).isFalse();
        assertThat(hasPrivilege("role_page_access", "SELECT")).isTrue();
        assertThat(hasPrivilege("role_page_access", "INSERT")).isTrue();
        assertThat(hasPrivilege("role_page_access", "DELETE")).isFalse();
        assertThat(hasColumnPrivilege("role_page_access", "can_read", "UPDATE")).isTrue();
        assertThat(hasColumnPrivilege("role_page_access", "page_code", "UPDATE")).isFalse();
        assertThat(hasColumnPrivilege("role_page_access", "role_id", "UPDATE")).isFalse();
        assertThat(hasColumnPrivilege("role_page_access", "tenant_id", "UPDATE")).isFalse();
    }

    // A role's name and description can be edited, but not which business it belongs to or whether it is the system role.
    @Test
    void runtimeRole_whenRoleColumnPrivilegesAreChecked_cannotMoveOrPromoteARole() {
        assertThat(hasColumnPrivilege("role", "name", "UPDATE")).isTrue();
        assertThat(hasColumnPrivilege("role", "access_version", "UPDATE")).isTrue();
        assertThat(hasColumnPrivilege("role", "tenant_id", "UPDATE")).isFalse();
        assertThat(hasColumnPrivilege("role", "is_system", "UPDATE")).isFalse();
        assertThat(hasPrivilege("role", "DELETE")).isFalse();
    }

    /**
     * Asks the database whether the application's role holds a table privilege.
     */
    private boolean hasPrivilege(String tableName, String privilege) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "select has_table_privilege(current_user, ?, ?)", Boolean.class, tableName, privilege));
    }

    /**
     * Asks the database whether the application's role holds a column privilege (the table-wide right does not count).
     */
    private boolean hasColumnPrivilege(String tableName, String columnName, String privilege) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "select has_column_privilege(current_user, ?, ?, ?)", Boolean.class, tableName, columnName,
                privilege));
    }
}
