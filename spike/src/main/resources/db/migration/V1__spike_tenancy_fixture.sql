-- SPIKE FIXTURE, not the production baseline. Runs as the owner role (app_migrator).
-- Shows the Row-Level Security pattern from ADR-0002 that every tenant table will follow.
-- Deviation recorded for the spike report: only spike_note and spike_contact carry the eight
-- mandatory audit columns; tenant and api_key are minimal.

-- Global table (no tenant_id, no RLS): the list of businesses.
CREATE TABLE tenant (
    id         uuid PRIMARY KEY,
    name       varchar(200) NOT NULL,
    created_at timestamptz  NOT NULL DEFAULT now()
);

-- Global table, hidden from the runtime role: API keys are resolved only through a function (S7).
CREATE TABLE api_key (
    id         uuid PRIMARY KEY,
    tenant_id  uuid         NOT NULL REFERENCES tenant (id),
    key_hash   varchar(128) NOT NULL UNIQUE,
    revoked_at timestamptz
);

-- Tenant table used by Hibernate @TenantId and the isolation tests.
CREATE TABLE spike_note (
    id               uuid PRIMARY KEY,
    tenant_id        uuid         NOT NULL REFERENCES tenant (id),
    title            varchar(200) NOT NULL,
    created_at       timestamptz  NOT NULL DEFAULT now(),
    created_by       varchar(100),
    updated_at       timestamptz  NOT NULL DEFAULT now(),
    updated_by       varchar(100),
    deleted_at       timestamptz,
    deleted_by       varchar(100),
    status           smallint     NOT NULL DEFAULT 1,
    audit_tracker_id varchar(64)
);
CREATE INDEX idx_spike_note_tenant_id_created_at ON spike_note (tenant_id, created_at);

-- Second tenant table with no entity: proves the catalog guard checks tables, not only mapped classes.
CREATE TABLE spike_contact (
    id               uuid PRIMARY KEY,
    tenant_id        uuid         NOT NULL REFERENCES tenant (id),
    full_name        varchar(200) NOT NULL,
    created_at       timestamptz  NOT NULL DEFAULT now(),
    created_by       varchar(100),
    updated_at       timestamptz  NOT NULL DEFAULT now(),
    updated_by       varchar(100),
    deleted_at       timestamptz,
    deleted_by       varchar(100),
    status           smallint     NOT NULL DEFAULT 1,
    audit_tracker_id varchar(64)
);
CREATE INDEX idx_spike_contact_tenant_id_created_at ON spike_contact (tenant_id, created_at);

-- Row-Level Security. FORCE makes the policy apply even to the table owner.
-- NULLIF handles the empty string a transaction-local setting leaves behind after it ends.
-- An unset or empty setting gives NULL, which matches no row: fail closed.
ALTER TABLE spike_note ENABLE ROW LEVEL SECURITY;
ALTER TABLE spike_note FORCE ROW LEVEL SECURITY;
CREATE POLICY spike_note_tenant_isolation ON spike_note
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE spike_contact ENABLE ROW LEVEL SECURITY;
ALTER TABLE spike_contact FORCE ROW LEVEL SECURITY;
CREATE POLICY spike_contact_tenant_isolation ON spike_contact
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

-- Explicit, per-table grants (no default privileges): least privilege for the runtime role.
GRANT SELECT ON tenant TO app_runtime;
GRANT SELECT, INSERT, UPDATE, DELETE ON spike_note TO app_runtime;
GRANT SELECT, INSERT, UPDATE, DELETE ON spike_contact TO app_runtime;

-- API key lookup before any tenant is known. The runtime role cannot read api_key directly;
-- it can only ask this function which tenant a given key hash belongs to.
CREATE FUNCTION resolve_api_key_tenant(p_key_hash varchar) RETURNS uuid
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = public, pg_temp
AS $$
    SELECT tenant_id FROM api_key WHERE key_hash = p_key_hash AND revoked_at IS NULL
$$;
REVOKE ALL ON FUNCTION resolve_api_key_tenant(varchar) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION resolve_api_key_tenant(varchar) TO app_runtime;
