-- V9: engagement core, first part (ADR-0017, plan 17-12-2026 step M2a): the history timeline, notes and responsible
-- persons that every parent record (inquiry now; lead, deal and ticket later) shares. Follow-ups and communication logs
-- come in a later migration (step M2b). Runs as the owner role app_migrator; the application runs as app_runtime, which
-- owns nothing and can neither delete rows nor bypass Row-Level Security.
--
-- A parent is named by parent_type + parent_id with no foreign key to the parent table (ADR-0003): the engagement module
-- must not know the parent modules. The service refuses a missing parent before it writes (ADR-0017 decision 1).
--
-- Tables:
--   history_event  append-only timeline; the runtime role can add and read, never change or remove
--   note           free text on a parent; added and read in this step (edit and delete come when a screen needs them)
--   assignment     a responsible person on a parent; removing one is a soft delete

CREATE TABLE history_event (
    id                uuid          PRIMARY KEY,
    tenant_id         uuid          NOT NULL REFERENCES tenant (id),
    parent_type       varchar(30)   NOT NULL,
    parent_id         uuid          NOT NULL,
    event_type        varchar(60)   NOT NULL,
    occurred_at       timestamptz   NOT NULL,
    -- Who did it; null for the system (an email sent, an inquiry received from the website).
    actor_user_id     uuid,
    -- A fixed short text that never holds personal data or free text typed by a user.
    summary           varchar(300)  NOT NULL,
    -- The note or assignment the event is about, or the person an assignment event is about.
    reference_id      uuid,
    created_at        timestamptz   NOT NULL DEFAULT now(),
    created_by        varchar(100),
    updated_at        timestamptz   NOT NULL DEFAULT now(),
    updated_by        varchar(100),
    deleted_at        timestamptz,
    deleted_by        varchar(100),
    status            smallint      NOT NULL DEFAULT 1,
    audit_tracker_id  varchar(64),
    version           bigint        NOT NULL DEFAULT 0,
    CONSTRAINT ck_history_event_parent_type CHECK (parent_type ~ '^[A-Z][A-Z0-9_]*$'),
    CONSTRAINT ck_history_event_event_type CHECK (event_type ~ '^[A-Z][A-Z0-9_]*$')
);
-- The timeline read: one parent, newest first, paged by (occurred_at, id).
CREATE INDEX idx_history_event_timeline
    ON history_event (tenant_id, parent_type, parent_id, occurred_at DESC, id DESC);

CREATE TABLE note (
    id                uuid          PRIMARY KEY,
    tenant_id         uuid          NOT NULL REFERENCES tenant (id),
    parent_type       varchar(30)   NOT NULL,
    parent_id         uuid          NOT NULL,
    body              varchar(4000) NOT NULL,
    created_at        timestamptz   NOT NULL DEFAULT now(),
    created_by        varchar(100),
    updated_at        timestamptz   NOT NULL DEFAULT now(),
    updated_by        varchar(100),
    deleted_at        timestamptz,
    deleted_by        varchar(100),
    status            smallint      NOT NULL DEFAULT 1,
    audit_tracker_id  varchar(64),
    version           bigint        NOT NULL DEFAULT 0,
    CONSTRAINT ck_note_parent_type CHECK (parent_type ~ '^[A-Z][A-Z0-9_]*$'),
    CONSTRAINT ck_note_body CHECK (length(btrim(body)) > 0)
);
-- Partial indexes say "status <> 9" because that is exactly the condition the entities add to every query (the soft-delete
-- restriction); PostgreSQL uses a partial index only when the query's condition implies the index's condition.
CREATE INDEX idx_note_parent ON note (tenant_id, parent_type, parent_id, created_at DESC, id DESC)
    WHERE status <> 9;

CREATE TABLE assignment (
    id                uuid          PRIMARY KEY,
    tenant_id         uuid          NOT NULL REFERENCES tenant (id),
    parent_type       varchar(30)   NOT NULL,
    parent_id         uuid          NOT NULL,
    assignee_user_id  uuid          NOT NULL REFERENCES app_user (id),
    created_at        timestamptz   NOT NULL DEFAULT now(),
    created_by        varchar(100),
    updated_at        timestamptz   NOT NULL DEFAULT now(),
    updated_by        varchar(100),
    deleted_at        timestamptz,
    deleted_by        varchar(100),
    status            smallint      NOT NULL DEFAULT 1,
    audit_tracker_id  varchar(64),
    version           bigint        NOT NULL DEFAULT 0,
    CONSTRAINT ck_assignment_parent_type CHECK (parent_type ~ '^[A-Z][A-Z0-9_]*$')
);
-- A person is assigned to a parent once; removing the assignment frees the place.
CREATE UNIQUE INDEX uq_assignment_live ON assignment (tenant_id, parent_type, parent_id, assignee_user_id)
    WHERE status <> 9;
-- "Which parents is this person responsible for" (the follow-up queue and the Dashboard use it later).
CREATE INDEX idx_assignment_assignee ON assignment (tenant_id, assignee_user_id) WHERE status <> 9;

ALTER TABLE history_event ENABLE ROW LEVEL SECURITY;
ALTER TABLE history_event FORCE ROW LEVEL SECURITY;
CREATE POLICY history_event_isolation ON history_event
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE note ENABLE ROW LEVEL SECURITY;
ALTER TABLE note FORCE ROW LEVEL SECURITY;
CREATE POLICY note_isolation ON note
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE assignment ENABLE ROW LEVEL SECURITY;
ALTER TABLE assignment FORCE ROW LEVEL SECURITY;
CREATE POLICY assignment_isolation ON assignment
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

-- Least privilege: the history and the notes are added and read only; an assignment is also changed (a removal is a
-- change of status). Nothing is ever deleted.
GRANT SELECT, INSERT ON history_event TO app_runtime;
GRANT SELECT, INSERT ON note TO app_runtime;
GRANT SELECT, INSERT, UPDATE ON assignment TO app_runtime;
