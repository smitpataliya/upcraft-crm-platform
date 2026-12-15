-- Login support (Phase 0 IAM step). Runs as the owner role app_migrator.
--   app_user        gets lockout and last-login columns
--   tenant_membership  links a user to a business (RLS table; role_id is added with the roles migration)
--   refresh_token   rotating refresh tokens, only the SHA-256 hash is stored (global, owned by a user)
--   find_active_memberships(user)  lists a user's active businesses before any tenant is chosen
-- Contract and decisions: docs/plans/15-12-2026 - upcraft-crm-platform_iam-login_plan.md

ALTER TABLE app_user
    ADD COLUMN failed_login_count integer     NOT NULL DEFAULT 0,
    ADD COLUMN locked_until       timestamptz,
    ADD COLUMN last_login_at      timestamptz;

CREATE TABLE tenant_membership (
    id                uuid         PRIMARY KEY,
    tenant_id         uuid         NOT NULL REFERENCES tenant (id),
    user_id           uuid         NOT NULL REFERENCES app_user (id),
    last_login_at     timestamptz,
    created_at        timestamptz  NOT NULL DEFAULT now(),
    created_by        varchar(100),
    updated_at        timestamptz  NOT NULL DEFAULT now(),
    updated_by        varchar(100),
    deleted_at        timestamptz,
    deleted_by        varchar(100),
    status            smallint     NOT NULL DEFAULT 1,
    audit_tracker_id  varchar(64),
    version           bigint       NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_tenant_membership_tenant_user ON tenant_membership (tenant_id, user_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_tenant_membership_user_id ON tenant_membership (user_id);

-- Row-Level Security: normal tenant policy. The second branch of USING lets one user's memberships be
-- read while app.login_user_id is set; only find_active_memberships() sets it (and clears it again).
-- WITH CHECK keeps writes strictly tenant-bound.
ALTER TABLE tenant_membership ENABLE ROW LEVEL SECURITY;
ALTER TABLE tenant_membership FORCE ROW LEVEL SECURITY;
CREATE POLICY tenant_membership_isolation ON tenant_membership
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid
           OR user_id = NULLIF(current_setting('app.login_user_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

CREATE TABLE refresh_token (
    id                uuid         PRIMARY KEY,
    user_id           uuid         NOT NULL REFERENCES app_user (id),
    family_id         uuid         NOT NULL,
    token_hash        varchar(64)  NOT NULL,
    -- The business chosen for this session. Named active_tenant_id on purpose: the table is global
    -- (owned by a user, not by a business), so it is not a tenant_id column for the RLS guard.
    active_tenant_id  uuid         REFERENCES tenant (id),
    expires_at        timestamptz  NOT NULL,
    rotated_at        timestamptz,
    revoked_at        timestamptz,
    created_at        timestamptz  NOT NULL DEFAULT now(),
    created_by        varchar(100),
    updated_at        timestamptz  NOT NULL DEFAULT now(),
    updated_by        varchar(100),
    deleted_at        timestamptz,
    deleted_by        varchar(100),
    status            smallint     NOT NULL DEFAULT 1,
    audit_tracker_id  varchar(64),
    version           bigint       NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_refresh_token_token_hash ON refresh_token (token_hash);
CREATE INDEX idx_refresh_token_family_id ON refresh_token (family_id);
CREATE INDEX idx_refresh_token_user_id ON refresh_token (user_id);

-- Least privilege for the runtime role. Creating users and memberships comes with provisioning.
GRANT SELECT, UPDATE ON app_user TO app_runtime;
GRANT SELECT ON tenant_membership TO app_runtime;
GRANT SELECT, INSERT, UPDATE ON refresh_token TO app_runtime;

-- Lists the active businesses of one user before any tenant is chosen (login, refresh, select-tenant).
-- SECURITY DEFINER runs as the table owner, which FORCE ROW LEVEL SECURITY also binds, so the function
-- sets app.login_user_id (transaction-local) for the length of the query and clears it afterwards.
CREATE FUNCTION find_active_memberships(p_user_id uuid) RETURNS TABLE (tenant_id uuid, tenant_name varchar)
    LANGUAGE plpgsql VOLATILE SECURITY DEFINER
    SET search_path = public, pg_temp
AS $$
BEGIN
    PERFORM set_config('app.login_user_id', p_user_id::text, true);
    RETURN QUERY
        SELECT t.id, t.name
          FROM tenant_membership m
          JOIN tenant t ON t.id = m.tenant_id
         WHERE m.user_id = p_user_id
           AND m.status = 1
           AND m.deleted_at IS NULL
           AND t.status = 1
           AND t.deleted_at IS NULL
           AND t.lifecycle_status <> 'SUSPENDED'
         ORDER BY t.name, t.id;
    PERFORM set_config('app.login_user_id', '', true);
    RETURN;
END
$$;
REVOKE ALL ON FUNCTION find_active_memberships(uuid) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION find_active_memberships(uuid) TO app_runtime;
