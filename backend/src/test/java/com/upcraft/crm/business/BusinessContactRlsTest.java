package com.upcraft.crm.business;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.upcraft.crm.business.support.AbstractCrmIntegrationTest;

/**
 * BC-4: the database protects the two tables even if application code forgets the tenant: with no tenant bound no
 * row is visible, with a tenant bound only its own rows are, a contact cannot point at another workspace's business
 * (composite foreign key), and the application's database role cannot delete rows.
 */
class BusinessContactRlsTest extends AbstractCrmIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // The application's own connection (non-owner role) sees nothing without a tenant, and only its own rows with one.
    @Test
    void runtimeConnection_whenTenantIsMissingOrBound_seesNothingOrOnlyOwnRows() throws Exception {
        Workspace workspaceA = createWorkspace("Rls A");
        Workspace workspaceB = createWorkspace("Rls B");
        UUID businessOfA = idOf(createBusiness(workspaceA.adminBearer(), "Rls Co A"));
        createContact(workspaceA.adminBearer(), businessOfA, "Rls Person A");
        createBusiness(workspaceB.adminBearer(), "Rls Co B");

        Integer businessesWithoutTenant = jdbcTemplate.queryForObject("select count(*) from business", Integer.class);
        Integer contactsWithoutTenant = jdbcTemplate.queryForObject("select count(*) from contact", Integer.class);
        Integer businessesOfA = callAsTenant(workspaceA.tenantId(),
                () -> jdbcTemplate.queryForObject("select count(*) from business", Integer.class));
        Integer contactsOfB = callAsTenant(workspaceB.tenantId(),
                () -> jdbcTemplate.queryForObject("select count(*) from contact", Integer.class));

        assertThat(businessesWithoutTenant).isZero();
        assertThat(contactsWithoutTenant).isZero();
        assertThat(businessesOfA).isEqualTo(1);
        assertThat(contactsOfB).isZero();
    }

    // A contact cannot be attached to a business of another workspace, even by a statement that bypasses the code.
    @Test
    void compositeForeignKey_whenContactNamesAnotherWorkspacesBusiness_isRefused() throws Exception {
        Workspace workspaceA = createWorkspace("Fk A");
        Workspace workspaceB = createWorkspace("Fk B");
        UUID businessOfA = idOf(createBusiness(workspaceA.adminBearer(), "Fk Co A"));

        assertThatThrownBy(() -> executeSuperuserUpdate("insert into contact (id, tenant_id, business_id, full_name, "
                + "title, responsibility) values (?, ?, ?, 'X', 'Y', 'Z')",
                UUID.randomUUID(), workspaceB.tenantId(), businessOfA))
                .hasStackTraceContaining("fk_contact_business");
    }

    // The runtime role may read, add and change rows but never delete them, and it owns neither table.
    @Test
    void runtimeRole_whenPrivilegesAreChecked_cannotDeleteOrOwn() {
        for (String tableName : new String[] {"business", "contact"}) {
            assertThat(jdbcTemplate.queryForObject(
                    "select has_table_privilege(current_user, ?, 'DELETE')", Boolean.class, tableName)).isFalse();
            assertThat(jdbcTemplate.queryForObject(
                    "select has_table_privilege(current_user, ?, 'INSERT')", Boolean.class, tableName)).isTrue();
            assertThat(jdbcTemplate.queryForObject(
                    "select tableowner = current_user from pg_tables where schemaname = 'public' and tablename = ?",
                    Boolean.class, tableName)).isFalse();
        }
    }
}
