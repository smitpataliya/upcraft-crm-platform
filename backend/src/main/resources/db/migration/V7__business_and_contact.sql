-- V7: the CRM organization ("business" in docs 02, 04 and 05, not the buyer's own company, which is the tenant) and
-- the people at it (contact). Runs as the owner role app_migrator; the application runs as app_runtime, which owns
-- nothing and can neither delete rows nor bypass Row-Level Security (ADR-0002, ADR-0008).
--
-- Nothing is hard-deleted: a deleted row keeps its data and gets status 9 with deleted_at and deleted_by, like every
-- other table. Business type and other master lists arrive with the master-data step (their columns are added then).
-- No pg_trgm index here: whether the migration role may create that extension is not verified; search uses ILIKE
-- on the btree-indexed columns until measurements ask for more.

CREATE TABLE business (
    id                uuid         PRIMARY KEY,
    tenant_id         uuid         NOT NULL REFERENCES tenant (id),
    name              varchar(200) NOT NULL,
    website           varchar(500),
    email             varchar(254),
    phone_primary     varchar(40),
    phone_secondary   varchar(40),
    address_line      varchar(300),
    city              varchar(100),
    state             varchar(100),
    country           varchar(100),
    industry          varchar(120),
    services          varchar(500),
    code              varchar(60),
    external_ref      varchar(120),
    is_active         boolean      NOT NULL DEFAULT true,
    created_at        timestamptz  NOT NULL DEFAULT now(),
    created_by        varchar(100),
    updated_at        timestamptz  NOT NULL DEFAULT now(),
    updated_by        varchar(100),
    deleted_at        timestamptz,
    deleted_by        varchar(100),
    status            smallint     NOT NULL DEFAULT 1,
    audit_tracker_id  varchar(64),
    version           bigint       NOT NULL DEFAULT 0,
    -- Target of the composite foreign key from contact: a contact can only belong to a business of its own tenant.
    CONSTRAINT uq_business_id_tenant UNIQUE (id, tenant_id)
);
CREATE INDEX idx_business_tenant_name ON business (tenant_id, lower(name)) WHERE deleted_at IS NULL;
CREATE INDEX idx_business_tenant_active_created ON business (tenant_id, is_active, created_at DESC)
    WHERE deleted_at IS NULL;

CREATE TABLE contact (
    id                   uuid         PRIMARY KEY,
    tenant_id            uuid         NOT NULL REFERENCES tenant (id),
    business_id          uuid         NOT NULL,
    full_name            varchar(200) NOT NULL,
    title                varchar(120) NOT NULL,
    email                varchar(254),
    phone                varchar(40),
    linkedin_url         varchar(500),
    responsibility       varchar(500) NOT NULL,
    remarks              varchar(2000),
    working_hours_start  time,
    working_hours_end    time,
    is_active            boolean      NOT NULL DEFAULT true,
    email_unsubscribed   boolean      NOT NULL DEFAULT false,
    traits               text[]       NOT NULL DEFAULT '{}',
    created_at           timestamptz  NOT NULL DEFAULT now(),
    created_by           varchar(100),
    updated_at           timestamptz  NOT NULL DEFAULT now(),
    updated_by           varchar(100),
    deleted_at           timestamptz,
    deleted_by           varchar(100),
    status               smallint     NOT NULL DEFAULT 1,
    audit_tracker_id     varchar(64),
    version              bigint       NOT NULL DEFAULT 0,
    CONSTRAINT fk_contact_business FOREIGN KEY (business_id, tenant_id) REFERENCES business (id, tenant_id),
    CONSTRAINT ck_contact_working_hours CHECK (
        (working_hours_start IS NULL AND working_hours_end IS NULL)
        OR (working_hours_start IS NOT NULL AND working_hours_end IS NOT NULL
            AND working_hours_start < working_hours_end)),
    -- The eight fixed personality traits (doc 01 section 1.4, doc 09 row 15). Defence in depth: the service checks too.
    CONSTRAINT ck_contact_traits CHECK (traits <@ ARRAY['ANALYTICAL', 'DECISIVE', 'RELATIONSHIP_FOCUSED',
        'INNOVATIVE', 'DETAIL_ORIENTED', 'RESULTS_DRIVEN', 'COLLABORATIVE', 'RISK_TAKER']::text[])
);
CREATE INDEX idx_contact_tenant_business ON contact (tenant_id, business_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_contact_tenant_email ON contact (tenant_id, lower(email)) WHERE deleted_at IS NULL;
CREATE INDEX idx_contact_tenant_name ON contact (tenant_id, lower(full_name)) WHERE deleted_at IS NULL;

ALTER TABLE business ENABLE ROW LEVEL SECURITY;
ALTER TABLE business FORCE ROW LEVEL SECURITY;
CREATE POLICY business_isolation ON business
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE contact ENABLE ROW LEVEL SECURITY;
ALTER TABLE contact FORCE ROW LEVEL SECURITY;
CREATE POLICY contact_isolation ON contact
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

-- Least privilege: rows are added, read and changed (a delete is a change of status), never removed.
GRANT SELECT, INSERT, UPDATE ON business TO app_runtime;
GRANT SELECT, INSERT, UPDATE ON contact TO app_runtime;
