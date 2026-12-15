-- Baseline for the platform (Phase 0). Runs as the owner role app_migrator; the application runs as
-- app_runtime, which owns nothing and cannot bypass Row-Level Security (ADR-0002, ADR-0008).
--
-- Scope of this file: the three global tables that exist before any tenant data does.
--   tenant      the list of businesses (global, no tenant_id, no RLS)
--   app_user    one login identity per person (global)
--   api_key     public-API keys; hidden from the runtime role, resolved only through a function
-- tenant_membership and refresh_token come with the login design (IAM step), roles and the page
-- registry with the access step, so each table is created together with the access pattern it serves.
--
-- Conventions applied (docs/04-data-model.md section 1, workspace database-entities rule):
--   singular snake_case table names (design doc 04; the workspace rule asks for plural. Owner decision open.)
--   id = UUID created by the application (UUIDv7), eight audit columns, plus version for optimistic locking.
--   status = record lifecycle (1 active, 0 inactive, 9 deleted, enum RecordStatus). A business state such
--   as TRIAL or SUSPENDED lives in its own column (lifecycle_status, account_status) so the two never mix.
--
-- Every tenant table added later must carry tenant_id and the policy pattern from docs/04 section 4;
-- the catalog guard test fails the build when one does not.

CREATE TABLE tenant (
    id                uuid         PRIMARY KEY,
    name              varchar(200) NOT NULL,
    slug              varchar(63)  NOT NULL,
    lifecycle_status  varchar(20)  NOT NULL DEFAULT 'TRIAL',
    timezone          varchar(64)  NOT NULL DEFAULT 'UTC',
    default_currency  char(3)      NOT NULL DEFAULT 'INR',
    locale            varchar(20)  NOT NULL DEFAULT 'en-IN',
    created_at        timestamptz  NOT NULL DEFAULT now(),
    created_by        varchar(100),
    updated_at        timestamptz  NOT NULL DEFAULT now(),
    updated_by        varchar(100),
    deleted_at        timestamptz,
    deleted_by        varchar(100),
    status            smallint     NOT NULL DEFAULT 1,
    audit_tracker_id  varchar(64),
    version           bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ck_tenant_lifecycle_status CHECK (lifecycle_status IN ('TRIAL', 'ACTIVE', 'SUSPENDED')),
    CONSTRAINT ck_tenant_slug_format CHECK (slug ~ '^[a-z0-9]([a-z0-9-]*[a-z0-9])?$')
);
CREATE UNIQUE INDEX uq_tenant_slug ON tenant (slug) WHERE deleted_at IS NULL;

CREATE TABLE app_user (
    id                uuid         PRIMARY KEY,
    email             varchar(320) NOT NULL,
    password_hash     varchar(255),
    full_name         varchar(200) NOT NULL,
    account_status    varchar(20)  NOT NULL DEFAULT 'INVITED',
    mfa_secret_enc    bytea,
    created_at        timestamptz  NOT NULL DEFAULT now(),
    created_by        varchar(100),
    updated_at        timestamptz  NOT NULL DEFAULT now(),
    updated_by        varchar(100),
    deleted_at        timestamptz,
    deleted_by        varchar(100),
    status            smallint     NOT NULL DEFAULT 1,
    audit_tracker_id  varchar(64),
    version           bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ck_app_user_account_status CHECK (account_status IN ('INVITED', 'ACTIVE', 'LOCKED', 'DISABLED'))
);
-- Email is unique ignoring case; the application also stores it lower-cased.
CREATE UNIQUE INDEX uq_app_user_email ON app_user (lower(email)) WHERE deleted_at IS NULL;

CREATE TABLE api_key (
    id                uuid         PRIMARY KEY,
    tenant_id         uuid         NOT NULL REFERENCES tenant (id),
    name              varchar(200) NOT NULL,
    key_prefix        varchar(16)  NOT NULL,
    key_hash          varchar(128) NOT NULL,
    scopes            text[]       NOT NULL DEFAULT '{}',
    allowed_origins   text[]       NOT NULL DEFAULT '{}',
    expires_at        timestamptz,
    revoked_at        timestamptz,
    last_used_at      timestamptz,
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
CREATE UNIQUE INDEX uq_api_key_key_hash ON api_key (key_hash);
CREATE INDEX idx_api_key_tenant_id ON api_key (tenant_id, created_at);

-- Explicit, per-table grants (no default privileges): least privilege for the runtime role.
-- app_user and the other identity tables get their grants in the migration that adds the login code.
GRANT SELECT ON tenant TO app_runtime;

-- API key lookup before any tenant is known. The runtime role cannot read api_key directly;
-- it can only ask this function which tenant a given key hash belongs to. Expired keys do not resolve.
CREATE FUNCTION resolve_api_key_tenant(p_key_hash varchar) RETURNS uuid
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = public, pg_temp
AS $$
    SELECT tenant_id
      FROM api_key
     WHERE key_hash = p_key_hash
       AND revoked_at IS NULL
       AND deleted_at IS NULL
       AND (expires_at IS NULL OR expires_at > now())
$$;
REVOKE ALL ON FUNCTION resolve_api_key_tenant(varchar) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION resolve_api_key_tenant(varchar) TO app_runtime;
