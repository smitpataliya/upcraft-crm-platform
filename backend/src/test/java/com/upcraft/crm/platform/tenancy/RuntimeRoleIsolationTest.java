package com.upcraft.crm.platform.tenancy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * AC-1: the application must run as a role that cannot bypass Row-Level Security. If it were a
 * superuser, a role with BYPASSRLS, or the table owner (without FORCE), every other isolation test
 * would pass for the wrong reason.
 */
class RuntimeRoleIsolationTest extends AbstractTenancyIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // The application connects as app_runtime, which is not a superuser and has no BYPASSRLS.
    @Test
    void runtimeRole_whenCatalogIsRead_isNotSuperuserAndHasNoBypassRls() {
        Map<String, Object> roleAttributes = jdbcTemplate.queryForMap(
                "select current_user as role_name, rolsuper, rolbypassrls from pg_roles where rolname = current_user");

        assertThat(roleAttributes.get("role_name")).isEqualTo(RUNTIME_ROLE_NAME);
        assertThat(roleAttributes.get("rolsuper")).isEqualTo(false);
        assertThat(roleAttributes.get("rolbypassrls")).isEqualTo(false);
    }

    // The runtime role owns no table, so it cannot alter policies or disable RLS.
    @Test
    void runtimeRole_whenOwnershipIsCounted_ownsNoTables() {
        Integer ownedTableCount = jdbcTemplate.queryForObject(
                "select count(*) from pg_tables where schemaname = 'public' and tableowner = current_user",
                Integer.class);

        assertThat(ownedTableCount).isZero();
    }

    // P-9: the runtime role cannot create businesses or accounts directly; the provisioning function is the only way.
    @Test
    void runtimeRole_whenInsertingBusinessOrAccountDirectly_isRefused() {
        Boolean canInsertTenant = jdbcTemplate.queryForObject(
                "select has_table_privilege(current_user, 'tenant', 'INSERT')", Boolean.class);
        Boolean canInsertAppUser = jdbcTemplate.queryForObject(
                "select has_table_privilege(current_user, 'app_user', 'INSERT')", Boolean.class);
        Boolean canRunProvisioningFunction = jdbcTemplate.queryForObject(
                "select has_function_privilege(current_user, "
                        + "'platform_create_business_and_buyer(uuid, varchar, varchar, uuid, varchar, varchar)', 'EXECUTE')",
                Boolean.class);
        Boolean canDeleteRoles = jdbcTemplate.queryForObject(
                "select has_table_privilege(current_user, 'role', 'DELETE')", Boolean.class);

        assertThat(canInsertTenant).isFalse();
        assertThat(canInsertAppUser).isFalse();
        assertThat(canRunProvisioningFunction).isTrue();
        assertThat(canDeleteRoles).isFalse();
    }

    // The api_key table is hidden from the runtime role; only the lookup function is reachable.
    @Test
    void runtimeRole_whenPrivilegeOnApiKeyIsChecked_hasNoTableAccess() {
        Boolean canSelectApiKey = jdbcTemplate.queryForObject(
                "select has_table_privilege(current_user, 'api_key', 'SELECT')", Boolean.class);

        assertThat(canSelectApiKey).isFalse();
    }
}
