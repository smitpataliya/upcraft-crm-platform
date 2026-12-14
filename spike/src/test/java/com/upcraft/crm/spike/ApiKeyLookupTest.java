package com.upcraft.crm.spike;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * AC-10: the public API must find the tenant of an API key before any tenant is known, without the
 * runtime role being able to list other tenants' keys. The key is stored hashed, the runtime role
 * has no access to the table, and the only door is a function that answers for one given hash.
 */
class ApiKeyLookupTest extends AbstractTenancySpikeTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // A valid hash resolves to its tenant with no tenant bound, and that tenant then reads only its own rows.
    @Test
    void resolveApiKeyTenant_whenHashIsValid_returnsTenantAndBindsIt() {
        UUID tenantAIdentifier = createTenant("tenant-a");
        UUID tenantBIdentifier = createTenant("tenant-b");
        UUID noteAIdentifier = insertNoteAsSuperuser(tenantAIdentifier, "note of A");
        UUID noteBIdentifier = insertNoteAsSuperuser(tenantBIdentifier, "note of B");
        String keyHash = String.format("hash-%s", UUID.randomUUID());
        executeSuperuserUpdate("insert into api_key (id, tenant_id, key_hash) values (?, ?, ?)",
                UUID.randomUUID(), tenantAIdentifier, keyHash);

        UUID resolvedTenantIdentifier = jdbcTemplate.queryForObject(
                "select resolve_api_key_tenant(?)", UUID.class, keyHash);
        List<UUID> visibleIdentifiers = callAsTenant(resolvedTenantIdentifier,
                () -> jdbcTemplate.queryForList("select id from spike_note", UUID.class));

        assertThat(resolvedTenantIdentifier).isEqualTo(tenantAIdentifier);
        assertThat(visibleIdentifiers).contains(noteAIdentifier).doesNotContain(noteBIdentifier);
    }

    // Unknown and revoked hashes resolve to nothing.
    @Test
    void resolveApiKeyTenant_whenHashIsUnknownOrRevoked_returnsNull() {
        UUID tenantAIdentifier = createTenant("tenant-a");
        String revokedKeyHash = String.format("hash-%s", UUID.randomUUID());
        executeSuperuserUpdate(
                "insert into api_key (id, tenant_id, key_hash, revoked_at) values (?, ?, ?, now())",
                UUID.randomUUID(), tenantAIdentifier, revokedKeyHash);

        UUID unknownResult = jdbcTemplate.queryForObject("select resolve_api_key_tenant('no-such-hash')", UUID.class);
        UUID revokedResult = jdbcTemplate.queryForObject("select resolve_api_key_tenant(?)", UUID.class, revokedKeyHash);

        assertThat(unknownResult).isNull();
        assertThat(revokedResult).isNull();
    }

    // The runtime role cannot read the key table directly, so a flaw in the app cannot list all keys.
    @Test
    void runtimeRole_whenReadingApiKeyTableDirectly_isDenied() {
        assertThatThrownBy(() -> jdbcTemplate.queryForList("select key_hash from api_key"))
                .isInstanceOf(DataAccessException.class);
    }
}
