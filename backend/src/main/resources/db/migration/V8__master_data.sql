-- V8: master data engine for simple lists (ADR-0016, plan 17-12-2026 step M1). Runs as the owner role app_migrator;
-- the application runs as app_runtime, which owns nothing and can neither delete rows nor bypass Row-Level Security.
--
-- Three tables:
--   master_type               global, code-owned definition of a list (like the page registry); read-only for the runtime role
--   master_type_default_item  global, the system items every business gets (the seed); read-only for the runtime role
--   master_item               one row per item per business; Row-Level Security forced; never hard-deleted
--
-- The two global tables are written only by Flyway, so they do not carry the per-row audit columns of tenant data.
-- Their ids are random (gen_random_uuid); tenant rows get time-ordered UUIDv7 ids from the application.
-- This step seeds five lists, the ones the Inquiry slice needs. The other lists of docs/09-master-data.md are added by
-- later migrations together with the module that uses them.

CREATE TABLE master_type (
    code               varchar(60)  PRIMARY KEY,
    name               varchar(120) NOT NULL,
    category_required  boolean      NOT NULL,
    categories         text[]       NOT NULL DEFAULT '{}',
    supports_color     boolean      NOT NULL DEFAULT false,
    page_code          varchar(60)  NOT NULL REFERENCES page (code),
    sort_order         integer      NOT NULL,
    CONSTRAINT ck_master_type_code CHECK (code ~ '^[A-Z][A-Z0-9_]*$'),
    -- A list has workflow categories exactly when its items must carry one.
    CONSTRAINT ck_master_type_categories CHECK (category_required = (cardinality(categories) > 0))
);

CREATE TABLE master_type_default_item (
    id          uuid         PRIMARY KEY,
    type_code   varchar(60)  NOT NULL REFERENCES master_type (code),
    code        varchar(60)  NOT NULL,
    label       varchar(120) NOT NULL,
    category    varchar(40),
    color       varchar(7),
    sort_order  integer      NOT NULL,
    CONSTRAINT uq_master_type_default_item UNIQUE (type_code, code),
    CONSTRAINT ck_master_type_default_item_code CHECK (code ~ '^[A-Z][A-Z0-9_]*$'),
    CONSTRAINT ck_master_type_default_item_color CHECK (color IS NULL OR color ~ '^#[0-9A-Fa-f]{6}$')
);

CREATE TABLE master_item (
    id                uuid         PRIMARY KEY,
    tenant_id         uuid         NOT NULL REFERENCES tenant (id),
    type_code         varchar(60)  NOT NULL REFERENCES master_type (code),
    code              varchar(60)  NOT NULL,
    label             varchar(120) NOT NULL,
    category          varchar(40),
    color             varchar(7),
    sort_order        integer      NOT NULL,
    is_system         boolean      NOT NULL DEFAULT false,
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
    -- Target of the composite foreign keys of the modules that use a list: a row can only point at an item of its own
    -- business and of the one list it is meant for (ADR-0016).
    CONSTRAINT uq_master_item_id_tenant_type UNIQUE (id, tenant_id, type_code),
    CONSTRAINT ck_master_item_code CHECK (code ~ '^[A-Z][A-Z0-9_]*$'),
    CONSTRAINT ck_master_item_color CHECK (color IS NULL OR color ~ '^#[0-9A-Fa-f]{6}$')
);
-- One live item per code within a business and list; a deleted item frees its code.
CREATE UNIQUE INDEX uq_master_item_tenant_type_code ON master_item (tenant_id, type_code, code)
    WHERE deleted_at IS NULL;
CREATE INDEX idx_master_item_tenant_type_order ON master_item (tenant_id, type_code, sort_order, code)
    WHERE deleted_at IS NULL;

ALTER TABLE master_item ENABLE ROW LEVEL SECURITY;
ALTER TABLE master_item FORCE ROW LEVEL SECURITY;
CREATE POLICY master_item_isolation ON master_item
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

-- Least privilege: items are added, read and changed (a delete is a change of status), never removed.
GRANT SELECT ON master_type TO app_runtime;
GRANT SELECT ON master_type_default_item TO app_runtime;
GRANT SELECT, INSERT, UPDATE ON master_item TO app_runtime;

-- The five lists of this step. Lists that drive workflow carry a fixed category (code logic uses the category, never
-- the label a business can rename). Access to a list is the access to the page named in page_code.
INSERT INTO master_type (code, name, category_required, categories, supports_color, page_code, sort_order) VALUES
    ('INQUIRY_STATUS',       'Inquiry statuses',        true,  ARRAY['OPEN', 'ACTIVE', 'CONVERTED', 'CLOSED'], true,  'QUERY_TYPES',      10),
    ('INQUIRY_QUERY_TYPE',   'Inquiry query types',     false, '{}',                                           false, 'QUERY_TYPES',      20),
    ('FOLLOW_UP_MODE',       'Follow-up modes',         true,  ARRAY['EMAIL', 'WHATSAPP', 'SMS', 'CALL', 'MEETING', 'VISIT'], false, 'FOLLOW_UP_LISTS', 30),
    ('COMMUNICATION_TYPE',   'Communication types',     true,  ARRAY['EMAIL', 'WHATSAPP', 'SMS', 'CALL', 'MEETING', 'VISIT'], false, 'FOLLOW_UP_LISTS', 40),
    ('COMMUNICATION_OUTCOME', 'Communication outcomes', true,  ARRAY['POSITIVE', 'NEUTRAL', 'NEGATIVE'],          false, 'FOLLOW_UP_LISTS', 50);

INSERT INTO master_type_default_item (id, type_code, code, label, category, color, sort_order) VALUES
    (gen_random_uuid(), 'INQUIRY_STATUS', 'NEW',         'New',         'OPEN',      '#2563EB', 10),
    (gen_random_uuid(), 'INQUIRY_STATUS', 'ASSIGNED',    'Assigned',    'ACTIVE',    '#7C3AED', 20),
    (gen_random_uuid(), 'INQUIRY_STATUS', 'IN_PROGRESS', 'In progress', 'ACTIVE',    '#D97706', 30),
    (gen_random_uuid(), 'INQUIRY_STATUS', 'CONVERTED',   'Converted',   'CONVERTED', '#16A34A', 40),
    (gen_random_uuid(), 'INQUIRY_STATUS', 'CLOSED',      'Closed',      'CLOSED',    '#6B7280', 50),

    (gen_random_uuid(), 'INQUIRY_QUERY_TYPE', 'GENERAL',     'General',     NULL, NULL, 10),
    (gen_random_uuid(), 'INQUIRY_QUERY_TYPE', 'PRICING',     'Pricing',     NULL, NULL, 20),
    (gen_random_uuid(), 'INQUIRY_QUERY_TYPE', 'TECHNICAL',   'Technical',   NULL, NULL, 30),
    (gen_random_uuid(), 'INQUIRY_QUERY_TYPE', 'PARTNERSHIP', 'Partnership', NULL, NULL, 40),
    (gen_random_uuid(), 'INQUIRY_QUERY_TYPE', 'OTHER',       'Other',       NULL, NULL, 50),

    (gen_random_uuid(), 'FOLLOW_UP_MODE', 'CALL',       'Call',       'CALL',     NULL, 10),
    (gen_random_uuid(), 'FOLLOW_UP_MODE', 'MEETING',    'Meeting',    'MEETING',  NULL, 20),
    (gen_random_uuid(), 'FOLLOW_UP_MODE', 'EMAIL',      'Email',      'EMAIL',    NULL, 30),
    (gen_random_uuid(), 'FOLLOW_UP_MODE', 'VIDEO_CALL', 'Video call', 'MEETING',  NULL, 40),
    (gen_random_uuid(), 'FOLLOW_UP_MODE', 'WHATSAPP',   'WhatsApp',   'WHATSAPP', NULL, 50),
    (gen_random_uuid(), 'FOLLOW_UP_MODE', 'SMS',        'SMS',        'SMS',      NULL, 60),
    (gen_random_uuid(), 'FOLLOW_UP_MODE', 'VISIT',      'Visit',      'VISIT',    NULL, 70),

    (gen_random_uuid(), 'COMMUNICATION_TYPE', 'CALL',               'Call',               'CALL',    NULL, 10),
    (gen_random_uuid(), 'COMMUNICATION_TYPE', 'EMAIL',              'Email',              'EMAIL',   NULL, 20),
    (gen_random_uuid(), 'COMMUNICATION_TYPE', 'FACE_TO_FACE',       'Face to face',       'VISIT',   NULL, 30),
    (gen_random_uuid(), 'COMMUNICATION_TYPE', 'TEAMS_CALL',         'Teams call',         'CALL',    NULL, 40),
    (gen_random_uuid(), 'COMMUNICATION_TYPE', 'CONFERENCE_MEETING', 'Conference meeting', 'MEETING', NULL, 50),

    (gen_random_uuid(), 'COMMUNICATION_OUTCOME', 'CONNECTED',             'Connected',             'POSITIVE', NULL, 10),
    (gen_random_uuid(), 'COMMUNICATION_OUTCOME', 'NO_RESPONSE',          'No response',           'NEGATIVE', NULL, 20),
    (gen_random_uuid(), 'COMMUNICATION_OUTCOME', 'CALLBACK_REQUESTED',   'Callback requested',    'NEUTRAL',  NULL, 30),
    (gen_random_uuid(), 'COMMUNICATION_OUTCOME', 'FOLLOW_UP_REQUIRED',   'Follow-up required',    'NEUTRAL',  NULL, 40),
    (gen_random_uuid(), 'COMMUNICATION_OUTCOME', 'INTERESTED',           'Interested',            'POSITIVE', NULL, 50),
    (gen_random_uuid(), 'COMMUNICATION_OUTCOME', 'NOT_INTERESTED',       'Not interested',        'NEGATIVE', NULL, 60),
    (gen_random_uuid(), 'COMMUNICATION_OUTCOME', 'NEED_MORE_INFORMATION', 'Need more information', 'NEUTRAL',  NULL, 70),
    (gen_random_uuid(), 'COMMUNICATION_OUTCOME', 'DEMO_REQUESTED',       'Demo requested',        'POSITIVE', NULL, 80),
    (gen_random_uuid(), 'COMMUNICATION_OUTCOME', 'PROPOSAL_REQUESTED',   'Proposal requested',    'POSITIVE', NULL, 90);
