-- V12: the inquiry (plan 17-12-2026 inquiry-internal-m3): an incoming request for contact, entered by hand in this
-- step. Runs as the owner role app_migrator; the application runs as app_runtime, which owns nothing and can neither
-- delete rows nor bypass Row-Level Security.
--
-- The status and the query type are items of two master lists (ADR-0016), referenced through the composite key
-- (item id, tenant, list code): the database refuses an item of another list or of another workspace. The business link
-- is optional and uses the composite key (business id, tenant). The columns of the public intake (consent, source
-- details, idempotency) are added by the step that builds the public endpoint, not here.
--
-- Tables:
--   inquiry             one row per inquiry
--   inquiry_number_seq  the next number of each workspace; the number is taken with a row-locked upsert in the same
--                       transaction as the insert, so numbers have no gaps. A counter, not a record: it has no audit
--                       or soft-delete columns, and it is never deleted.

CREATE TABLE inquiry (
    id                  uuid          PRIMARY KEY,
    tenant_id           uuid          NOT NULL REFERENCES tenant (id),
    number              varchar(20)   NOT NULL,
    source              varchar(20)   NOT NULL DEFAULT 'MANUAL',
    requester_name      varchar(200)  NOT NULL,
    requester_email     varchar(254)  NOT NULL,
    requester_phone     varchar(40),
    company_name        varchar(200),
    business_id         uuid,
    query_type_item_id  uuid          NOT NULL,
    query_type_code     varchar(60)   GENERATED ALWAYS AS ('INQUIRY_QUERY_TYPE') STORED,
    status_item_id      uuid          NOT NULL,
    status_type_code    varchar(60)   GENERATED ALWAYS AS ('INQUIRY_STATUS') STORED,
    subject             varchar(200)  NOT NULL,
    message             varchar(5000) NOT NULL,
    closed_at           timestamptz,
    closed_by_user_id   uuid          REFERENCES app_user (id),
    closed_reason       varchar(500),
    created_at          timestamptz   NOT NULL DEFAULT now(),
    created_by          varchar(100),
    updated_at          timestamptz   NOT NULL DEFAULT now(),
    updated_by          varchar(100),
    deleted_at          timestamptz,
    deleted_by          varchar(100),
    status              smallint      NOT NULL DEFAULT 1,
    audit_tracker_id    varchar(64),
    version             bigint        NOT NULL DEFAULT 0,
    -- Target of the composite foreign keys of later tables (for example the lead an inquiry is converted to).
    CONSTRAINT uq_inquiry_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT uq_inquiry_tenant_number UNIQUE (tenant_id, number),
    CONSTRAINT fk_inquiry_business FOREIGN KEY (business_id, tenant_id) REFERENCES business (id, tenant_id),
    CONSTRAINT fk_inquiry_query_type FOREIGN KEY (query_type_item_id, tenant_id, query_type_code)
        REFERENCES master_item (id, tenant_id, type_code),
    CONSTRAINT fk_inquiry_status FOREIGN KEY (status_item_id, tenant_id, status_type_code)
        REFERENCES master_item (id, tenant_id, type_code),
    CONSTRAINT ck_inquiry_source CHECK (source IN ('MANUAL', 'WEBSITE_API', 'IMPORT')),
    CONSTRAINT ck_inquiry_requester_name CHECK (length(btrim(requester_name)) > 0),
    CONSTRAINT ck_inquiry_subject CHECK (length(btrim(subject)) > 0),
    CONSTRAINT ck_inquiry_message CHECK (length(btrim(message)) > 0),
    -- A closed inquiry says when, by whom and why it was closed; no other inquiry does.
    CONSTRAINT ck_inquiry_closure CHECK ((closed_at IS NULL) = (closed_by_user_id IS NULL)
        AND (closed_at IS NULL) = (closed_reason IS NULL))
);

-- Every index starts with tenant_id and skips deleted rows with the predicate the application's own queries carry
-- (status <> 9), so the planner can use it (see V11).
-- The list, newest first, with and without a status filter.
CREATE INDEX idx_inquiry_tenant_created ON inquiry (tenant_id, created_at DESC, id DESC) WHERE status <> 9;
CREATE INDEX idx_inquiry_tenant_status_created ON inquiry (tenant_id, status_item_id, created_at DESC, id DESC)
    WHERE status <> 9;
-- Search by the requester's email (stored in lower case).
CREATE INDEX idx_inquiry_tenant_email ON inquiry (tenant_id, lower(requester_email)) WHERE status <> 9;
-- The inquiries of one business.
CREATE INDEX idx_inquiry_tenant_business ON inquiry (tenant_id, business_id)
    WHERE business_id IS NOT NULL AND status <> 9;
-- "Is this query type still used?" when a list item is deleted.
CREATE INDEX idx_inquiry_tenant_query_type ON inquiry (tenant_id, query_type_item_id) WHERE status <> 9;

CREATE TABLE inquiry_number_seq (
    tenant_id   uuid        PRIMARY KEY REFERENCES tenant (id),
    next_value  bigint      NOT NULL,
    updated_at  timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT ck_inquiry_number_seq_next CHECK (next_value > 0)
);

ALTER TABLE inquiry ENABLE ROW LEVEL SECURITY;
ALTER TABLE inquiry FORCE ROW LEVEL SECURITY;
CREATE POLICY inquiry_isolation ON inquiry
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE inquiry_number_seq ENABLE ROW LEVEL SECURITY;
ALTER TABLE inquiry_number_seq FORCE ROW LEVEL SECURITY;
CREATE POLICY inquiry_number_seq_isolation ON inquiry_number_seq
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

-- Least privilege: rows are added and changed; nothing is ever deleted.
GRANT SELECT, INSERT, UPDATE ON inquiry TO app_runtime;
GRANT SELECT, INSERT, UPDATE ON inquiry_number_seq TO app_runtime;
