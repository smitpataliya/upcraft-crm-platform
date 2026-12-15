package com.upcraft.crm.platform.tenancy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * AC-9: every table that has a tenant_id column must have Row-Level Security enabled and forced
 * and at least one policy. This is the guard that fails the build when a future migration forgets.
 * A guard that never fails proves nothing, so a negative control creates a bad table and checks
 * that the guard catches it.
 */
class RlsCatalogGuardTest extends AbstractTenancyIntegrationTest {

    // Tables with tenant_id that are global by design and are protected another way (function only).
    // Adding a name here needs the owner's review: it removes that table from the guard.
    private static final String GLOBAL_TABLE_ALLOW_LIST = "'api_key'";

    private static final String UNPROTECTED_TENANT_TABLES_SQL = String.format("""
            select c.relname
              from pg_class c
              join pg_namespace n on n.oid = c.relnamespace
             where n.nspname = 'public'
               and c.relkind = 'r'
               and c.relname not in (%s)
               and exists (select 1 from pg_attribute a
                            where a.attrelid = c.oid and a.attname = 'tenant_id' and not a.attisdropped)
               and not (c.relrowsecurity
                        and c.relforcerowsecurity
                        and exists (select 1 from pg_policy p where p.polrelid = c.oid))
             order by c.relname
            """, GLOBAL_TABLE_ALLOW_LIST);

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // The real schema has no tenant table without enabled, forced RLS and a policy.
    @Test
    void tenantTables_whenCatalogIsChecked_allHaveEnabledForcedRlsAndPolicy() {
        List<String> unprotectedTableNames = jdbcTemplate.queryForList(UNPROTECTED_TENANT_TABLES_SQL, String.class);

        assertThat(unprotectedTableNames).isEmpty();
    }

    // Negative control: a table with tenant_id and no RLS must be reported by the same query.
    @Test
    void guardQuery_whenTableWithTenantIdHasNoRls_reportsThatTable() {
        executeSuperuserUpdate("create table guard_probe_no_rls (id uuid primary key, tenant_id uuid not null)");
        try {
            List<String> unprotectedTableNames =
                    jdbcTemplate.queryForList(UNPROTECTED_TENANT_TABLES_SQL, String.class);

            assertThat(unprotectedTableNames).containsExactly("guard_probe_no_rls");
        } finally {
            executeSuperuserUpdate("drop table guard_probe_no_rls");
        }
    }
}
