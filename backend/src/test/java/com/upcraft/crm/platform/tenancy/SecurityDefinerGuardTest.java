package com.upcraft.crm.platform.tenancy;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/**
 * Security review finding 8: every SECURITY DEFINER function runs with its owner's rights, so each one
 * must pin its search_path to pg_catalog and pg_temp. A function created later without it fails here.
 */
class SecurityDefinerGuardTest extends AbstractTenancyIntegrationTest {

    // No SECURITY DEFINER function in the public schema may rely on the caller's search_path.
    @Test
    void securityDefinerFunctions_allPinTheirSearchPath() {
        String unpinnedFunctionCount = readSuperuserString(
                "select count(*)::text from pg_proc p join pg_namespace n on n.oid = p.pronamespace "
                        + "where n.nspname = 'public' and p.prosecdef "
                        + "and coalesce(array_to_string(p.proconfig, ','), '') not like '%search_path=pg_catalog, pg_temp%'");
        String definerFunctionCount = readSuperuserString(
                "select count(*)::text from pg_proc p join pg_namespace n on n.oid = p.pronamespace "
                        + "where n.nspname = 'public' and p.prosecdef");

        assertThat(definerFunctionCount).as("the guard must actually see the functions").isEqualTo("4");
        assertThat(unpinnedFunctionCount).isEqualTo("0");
    }
}
