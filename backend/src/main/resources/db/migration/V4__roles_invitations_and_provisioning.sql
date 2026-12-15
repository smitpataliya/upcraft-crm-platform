-- Provisioning step (IAM): roles, invitations and the privileged "create a business" function.
-- Runs as the owner role app_migrator. Contract and decisions:
--   docs/plans/15-12-2026 - upcraft-crm-platform_iam-provisioning_plan.md, docs/decisions/ADR-0011-business-provisioning.md
--
--   role            per-business roles. Only the system ADMIN role exists in this step; the page-access matrix
--                   comes with the next step (ADMIN has every page by rule, so it needs no matrix rows).
--   tenant_membership  gets role_id (same business, enforced by a composite foreign key) and membership_status
--   invitation      single-use invitation of one membership; only the SHA-256 hash of the token is stored
--   platform_create_business_and_buyer(...)  inserts one tenant and one password-less INVITED account; the only
--                   way the runtime role can create those global rows (no INSERT grant on tenant or app_user)
--   find_invitation_for_acceptance(hash)     finds a usable invitation before any tenant is bound
--   find_active_memberships(user)            now lists ACTIVE memberships only
-- Assumption: no deployed database holds memberships yet, so the new NOT NULL columns need no backfill.

CREATE TABLE role (
    id                uuid         PRIMARY KEY,
    tenant_id         uuid         NOT NULL REFERENCES tenant (id),
    name              varchar(100) NOT NULL,
    description       varchar(500),
    is_system         boolean      NOT NULL DEFAULT false,
    access_version    bigint       NOT NULL DEFAULT 1,
    created_at        timestamptz  NOT NULL DEFAULT now(),
    created_by        varchar(100),
    updated_at        timestamptz  NOT NULL DEFAULT now(),
    updated_by        varchar(100),
    deleted_at        timestamptz,
    deleted_by        varchar(100),
    status            smallint     NOT NULL DEFAULT 1,
    audit_tracker_id  varchar(64),
    version           bigint       NOT NULL DEFAULT 0,
    -- Target of the composite foreign key from tenant_membership: a role can only be used in its own business.
    CONSTRAINT uq_role_id_tenant UNIQUE (id, tenant_id)
);
CREATE UNIQUE INDEX uq_role_tenant_name ON role (tenant_id, lower(name)) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX uq_role_tenant_system ON role (tenant_id) WHERE is_system AND deleted_at IS NULL;

ALTER TABLE role ENABLE ROW LEVEL SECURITY;
ALTER TABLE role FORCE ROW LEVEL SECURITY;
CREATE POLICY role_isolation ON role
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE tenant_membership
    ADD COLUMN role_id           uuid        NOT NULL,
    ADD COLUMN membership_status varchar(20) NOT NULL,
    ADD CONSTRAINT fk_tenant_membership_role FOREIGN KEY (role_id, tenant_id) REFERENCES role (id, tenant_id),
    ADD CONSTRAINT ck_tenant_membership_membership_status CHECK (membership_status IN ('INVITED', 'ACTIVE', 'DISABLED'));
CREATE INDEX idx_tenant_membership_role_id ON tenant_membership (role_id);

CREATE TABLE invitation (
    id                uuid         PRIMARY KEY,
    tenant_id         uuid         NOT NULL REFERENCES tenant (id),
    membership_id     uuid         NOT NULL REFERENCES tenant_membership (id),
    user_id           uuid         NOT NULL REFERENCES app_user (id),
    token_hash        varchar(64)  NOT NULL,
    expires_at        timestamptz  NOT NULL,
    accepted_at       timestamptz,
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
CREATE UNIQUE INDEX uq_invitation_token_hash ON invitation (token_hash);
CREATE INDEX idx_invitation_membership_id ON invitation (membership_id);

-- Normal tenant policy. The second branch of USING lets find_invitation_for_acceptance() read the one row whose
-- token hash it was given (the function sets app.invitation_token_hash for the length of its query and clears it).
-- WITH CHECK keeps every write strictly tenant-bound.
ALTER TABLE invitation ENABLE ROW LEVEL SECURITY;
ALTER TABLE invitation FORCE ROW LEVEL SECURITY;
CREATE POLICY invitation_isolation ON invitation
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid
           OR token_hash = NULLIF(current_setting('app.invitation_token_hash', true), ''))
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

-- Least privilege for the runtime role. Neither table is ever deleted from by the application.
GRANT SELECT, INSERT ON role TO app_runtime;
GRANT INSERT, UPDATE ON tenant_membership TO app_runtime;
GRANT SELECT, INSERT, UPDATE ON invitation TO app_runtime;

-- Creates one business and its buyer account. Returns CREATED, SLUG_TAKEN or EMAIL_TAKEN; on a taken value nothing
-- is written (the inner block is rolled back). The rest of provisioning (role, membership, invitation) is written
-- afterwards by normal code under Row-Level Security in the same transaction.
CREATE FUNCTION platform_create_business_and_buyer(
        p_tenant_id uuid, p_tenant_name varchar, p_slug varchar,
        p_user_id uuid, p_email varchar, p_full_name varchar) RETURNS varchar
    LANGUAGE plpgsql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
DECLARE
    v_violated_index text;
BEGIN
    BEGIN
        INSERT INTO public.tenant (id, name, slug, created_by, updated_by)
        VALUES (p_tenant_id, p_tenant_name, p_slug, 'provisioning', 'provisioning');
        INSERT INTO public.app_user (id, email, full_name, account_status, created_by, updated_by)
        VALUES (p_user_id, pg_catalog.lower(p_email), p_full_name, 'INVITED', 'provisioning', 'provisioning');
    EXCEPTION WHEN unique_violation THEN
        GET STACKED DIAGNOSTICS v_violated_index = CONSTRAINT_NAME;
        IF v_violated_index = 'uq_tenant_slug' THEN
            RETURN 'SLUG_TAKEN';
        ELSIF v_violated_index = 'uq_app_user_email' THEN
            RETURN 'EMAIL_TAKEN';
        END IF;
        RAISE;
    END;
    RETURN 'CREATED';
END
$$;
REVOKE ALL ON FUNCTION platform_create_business_and_buyer(uuid, varchar, varchar, uuid, varchar, varchar) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION platform_create_business_and_buyer(uuid, varchar, varchar, uuid, varchar, varchar) TO app_runtime;

-- Finds the one usable invitation for a token hash (unused, not revoked, not expired) before any business is bound.
CREATE FUNCTION find_invitation_for_acceptance(p_token_hash varchar)
    RETURNS TABLE (invitation_id uuid, tenant_id uuid, membership_id uuid, user_id uuid)
    LANGUAGE plpgsql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
BEGIN
    PERFORM pg_catalog.set_config('app.invitation_token_hash', p_token_hash, true);
    RETURN QUERY
        SELECT i.id, i.tenant_id, i.membership_id, i.user_id
          FROM public.invitation i
         WHERE i.token_hash = p_token_hash
           AND i.accepted_at IS NULL
           AND i.revoked_at IS NULL
           AND i.deleted_at IS NULL
           AND i.expires_at > pg_catalog.now();
    PERFORM pg_catalog.set_config('app.invitation_token_hash', '', true);
    RETURN;
END
$$;
REVOKE ALL ON FUNCTION find_invitation_for_acceptance(varchar) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION find_invitation_for_acceptance(varchar) TO app_runtime;

-- Same function and signature as V3, now listing ACTIVE memberships only (an INVITED or DISABLED one cannot sign in).
CREATE OR REPLACE FUNCTION find_active_memberships(p_user_id uuid) RETURNS TABLE (tenant_id uuid, tenant_name varchar)
    LANGUAGE plpgsql VOLATILE SECURITY DEFINER
    SET search_path = pg_catalog, pg_temp
AS $$
BEGIN
    PERFORM pg_catalog.set_config('app.login_user_id', p_user_id::text, true);
    RETURN QUERY
        SELECT t.id, t.name
          FROM public.tenant_membership m
          JOIN public.tenant t ON t.id = m.tenant_id
         WHERE m.user_id = p_user_id
           AND m.membership_status = 'ACTIVE'
           AND m.status = 1
           AND m.deleted_at IS NULL
           AND t.status = 1
           AND t.deleted_at IS NULL
           AND t.lifecycle_status <> 'SUSPENDED'
         ORDER BY t.name, t.id;
    PERFORM pg_catalog.set_config('app.login_user_id', '', true);
    RETURN;
END
$$;
