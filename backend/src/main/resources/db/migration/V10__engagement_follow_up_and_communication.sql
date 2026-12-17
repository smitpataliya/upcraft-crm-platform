-- V10: engagement core, second part (ADR-0017, plan 17-12-2026 step M2b): follow-ups and communication logs, each with
-- the contacts they involve. Runs as the owner role app_migrator; the application runs as app_runtime, which owns nothing
-- and can neither delete rows nor bypass Row-Level Security.
--
-- A parent is named by parent_type + parent_id with no foreign key to the parent table (ADR-0003). Items of a master list
-- (follow-up mode, communication type, communication outcome) are referenced through the composite key (item id, tenant,
-- list code): the database refuses an item of another list or of another business (ADR-0016, proven by MD-4). The list
-- code is a stored generated column holding a constant, so the code cannot differ from the list the column is meant for.
--
-- Tables:
--   follow_up                    something to do on a date; "overdue" is computed, never stored (ADR-0017 decision 5)
--   follow_up_contact            the contacts a follow-up involves
--   communication_log            a conversation that happened (call, meeting, email, ...)
--   communication_log_contact    the contacts a conversation involved

-- Lets other tables refer to a contact together with its workspace, so a contact of another workspace cannot be linked.
ALTER TABLE contact ADD CONSTRAINT uq_contact_id_tenant UNIQUE (id, tenant_id);

CREATE TABLE follow_up (
    id                    uuid          PRIMARY KEY,
    tenant_id             uuid          NOT NULL REFERENCES tenant (id),
    parent_type           varchar(30)   NOT NULL,
    parent_id             uuid          NOT NULL,
    subject               varchar(200)  NOT NULL,
    description           varchar(2000),
    mode_item_id          uuid          NOT NULL,
    mode_type_code        varchar(60)   GENERATED ALWAYS AS ('FOLLOW_UP_MODE') STORED,
    scheduled_at          timestamptz   NOT NULL,
    -- SCHEDULED is open. COMPLETED, RESCHEDULED (replaced by a new follow-up) and CANCELLED are final.
    follow_up_status      varchar(20)   NOT NULL DEFAULT 'SCHEDULED',
    assignee_user_id      uuid          NOT NULL REFERENCES app_user (id),
    outcome_item_id       uuid,
    outcome_type_code     varchar(60)   GENERATED ALWAYS AS ('COMMUNICATION_OUTCOME') STORED,
    completed_at          timestamptz,
    completed_by_user_id  uuid          REFERENCES app_user (id),
    completion_note       varchar(2000),
    -- Set on the new follow-up that replaces a rescheduled one.
    previous_follow_up_id uuid,
    created_at            timestamptz   NOT NULL DEFAULT now(),
    created_by            varchar(100),
    updated_at            timestamptz   NOT NULL DEFAULT now(),
    updated_by            varchar(100),
    deleted_at            timestamptz,
    deleted_by            varchar(100),
    status                smallint      NOT NULL DEFAULT 1,
    audit_tracker_id      varchar(64),
    version               bigint        NOT NULL DEFAULT 0,
    CONSTRAINT uq_follow_up_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_follow_up_mode FOREIGN KEY (mode_item_id, tenant_id, mode_type_code)
        REFERENCES master_item (id, tenant_id, type_code),
    CONSTRAINT fk_follow_up_outcome FOREIGN KEY (outcome_item_id, tenant_id, outcome_type_code)
        REFERENCES master_item (id, tenant_id, type_code),
    CONSTRAINT fk_follow_up_previous FOREIGN KEY (previous_follow_up_id, tenant_id)
        REFERENCES follow_up (id, tenant_id),
    CONSTRAINT ck_follow_up_parent_type CHECK (parent_type ~ '^[A-Z][A-Z0-9_]*$'),
    CONSTRAINT ck_follow_up_subject CHECK (length(btrim(subject)) > 0),
    CONSTRAINT ck_follow_up_status CHECK (follow_up_status IN ('SCHEDULED', 'COMPLETED', 'RESCHEDULED', 'CANCELLED')),
    -- A completed follow-up says who finished it, when, and with which outcome; no other follow-up does.
    CONSTRAINT ck_follow_up_completion CHECK ((follow_up_status = 'COMPLETED') = (
        completed_at IS NOT NULL AND completed_by_user_id IS NOT NULL AND outcome_item_id IS NOT NULL))
);
-- The follow-ups of one parent, newest scheduled first.
-- Partial indexes say "status <> 9" because that is exactly the condition the entities add to every query (the soft-delete
-- restriction); PostgreSQL uses a partial index only when the query's condition implies the index's condition.
CREATE INDEX idx_follow_up_parent ON follow_up (tenant_id, parent_type, parent_id, scheduled_at DESC, id DESC)
    WHERE status <> 9;
-- "My follow-ups": the open ones of one person by date (overdue, today, upcoming are ranges of scheduled_at).
CREATE INDEX idx_follow_up_queue ON follow_up (tenant_id, assignee_user_id, scheduled_at, id)
    WHERE follow_up_status = 'SCHEDULED' AND status <> 9;
-- "Is this list item still used" (the master data engine asks before it deletes an item).
CREATE INDEX idx_follow_up_mode ON follow_up (tenant_id, mode_item_id) WHERE status <> 9;
CREATE INDEX idx_follow_up_outcome ON follow_up (tenant_id, outcome_item_id)
    WHERE outcome_item_id IS NOT NULL AND status <> 9;

CREATE TABLE follow_up_contact (
    id                uuid          PRIMARY KEY,
    tenant_id         uuid          NOT NULL REFERENCES tenant (id),
    follow_up_id      uuid          NOT NULL,
    contact_id        uuid          NOT NULL,
    created_at        timestamptz   NOT NULL DEFAULT now(),
    created_by        varchar(100),
    updated_at        timestamptz   NOT NULL DEFAULT now(),
    updated_by        varchar(100),
    deleted_at        timestamptz,
    deleted_by        varchar(100),
    status            smallint      NOT NULL DEFAULT 1,
    audit_tracker_id  varchar(64),
    version           bigint        NOT NULL DEFAULT 0,
    CONSTRAINT fk_follow_up_contact_follow_up FOREIGN KEY (follow_up_id, tenant_id)
        REFERENCES follow_up (id, tenant_id),
    CONSTRAINT fk_follow_up_contact_contact FOREIGN KEY (contact_id, tenant_id) REFERENCES contact (id, tenant_id)
);
CREATE UNIQUE INDEX uq_follow_up_contact_live ON follow_up_contact (tenant_id, follow_up_id, contact_id)
    WHERE status <> 9;
CREATE INDEX idx_follow_up_contact_contact ON follow_up_contact (tenant_id, contact_id) WHERE status <> 9;

CREATE TABLE communication_log (
    id                  uuid          PRIMARY KEY,
    tenant_id           uuid          NOT NULL REFERENCES tenant (id),
    parent_type         varchar(30)   NOT NULL,
    parent_id           uuid          NOT NULL,
    type_item_id        uuid          NOT NULL,
    type_type_code      varchar(60)   GENERATED ALWAYS AS ('COMMUNICATION_TYPE') STORED,
    direction           varchar(10)   NOT NULL,
    subject             varchar(200)  NOT NULL,
    agenda              varchar(2000),
    started_at          timestamptz   NOT NULL,
    duration_minutes    integer,
    outcome_item_id     uuid,
    outcome_type_code   varchar(60)   GENERATED ALWAYS AS ('COMMUNICATION_OUTCOME') STORED,
    comment             varchar(2000),
    logged_by_user_id   uuid          NOT NULL REFERENCES app_user (id),
    -- The follow-up this conversation belongs to, when it came from one.
    follow_up_id        uuid,
    created_at          timestamptz   NOT NULL DEFAULT now(),
    created_by          varchar(100),
    updated_at          timestamptz   NOT NULL DEFAULT now(),
    updated_by          varchar(100),
    deleted_at          timestamptz,
    deleted_by          varchar(100),
    status              smallint      NOT NULL DEFAULT 1,
    audit_tracker_id    varchar(64),
    version             bigint        NOT NULL DEFAULT 0,
    CONSTRAINT uq_communication_log_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_communication_log_type FOREIGN KEY (type_item_id, tenant_id, type_type_code)
        REFERENCES master_item (id, tenant_id, type_code),
    CONSTRAINT fk_communication_log_outcome FOREIGN KEY (outcome_item_id, tenant_id, outcome_type_code)
        REFERENCES master_item (id, tenant_id, type_code),
    CONSTRAINT fk_communication_log_follow_up FOREIGN KEY (follow_up_id, tenant_id)
        REFERENCES follow_up (id, tenant_id),
    CONSTRAINT ck_communication_log_parent_type CHECK (parent_type ~ '^[A-Z][A-Z0-9_]*$'),
    CONSTRAINT ck_communication_log_direction CHECK (direction IN ('INBOUND', 'OUTBOUND')),
    CONSTRAINT ck_communication_log_subject CHECK (length(btrim(subject)) > 0),
    CONSTRAINT ck_communication_log_duration CHECK (duration_minutes IS NULL OR duration_minutes BETWEEN 0 AND 1440)
);
CREATE INDEX idx_communication_log_parent
    ON communication_log (tenant_id, parent_type, parent_id, started_at DESC, id DESC) WHERE status <> 9;
CREATE INDEX idx_communication_log_type ON communication_log (tenant_id, type_item_id) WHERE status <> 9;
CREATE INDEX idx_communication_log_outcome ON communication_log (tenant_id, outcome_item_id)
    WHERE outcome_item_id IS NOT NULL AND status <> 9;

CREATE TABLE communication_log_contact (
    id                    uuid          PRIMARY KEY,
    tenant_id             uuid          NOT NULL REFERENCES tenant (id),
    communication_log_id  uuid          NOT NULL,
    contact_id            uuid          NOT NULL,
    created_at            timestamptz   NOT NULL DEFAULT now(),
    created_by            varchar(100),
    updated_at            timestamptz   NOT NULL DEFAULT now(),
    updated_by            varchar(100),
    deleted_at            timestamptz,
    deleted_by            varchar(100),
    status                smallint      NOT NULL DEFAULT 1,
    audit_tracker_id      varchar(64),
    version               bigint        NOT NULL DEFAULT 0,
    CONSTRAINT fk_communication_log_contact_log FOREIGN KEY (communication_log_id, tenant_id)
        REFERENCES communication_log (id, tenant_id),
    CONSTRAINT fk_communication_log_contact_contact FOREIGN KEY (contact_id, tenant_id)
        REFERENCES contact (id, tenant_id)
);
CREATE UNIQUE INDEX uq_communication_log_contact_live
    ON communication_log_contact (tenant_id, communication_log_id, contact_id) WHERE status <> 9;
CREATE INDEX idx_communication_log_contact_contact ON communication_log_contact (tenant_id, contact_id)
    WHERE status <> 9;

ALTER TABLE follow_up ENABLE ROW LEVEL SECURITY;
ALTER TABLE follow_up FORCE ROW LEVEL SECURITY;
CREATE POLICY follow_up_isolation ON follow_up
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE follow_up_contact ENABLE ROW LEVEL SECURITY;
ALTER TABLE follow_up_contact FORCE ROW LEVEL SECURITY;
CREATE POLICY follow_up_contact_isolation ON follow_up_contact
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE communication_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE communication_log FORCE ROW LEVEL SECURITY;
CREATE POLICY communication_log_isolation ON communication_log
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

ALTER TABLE communication_log_contact ENABLE ROW LEVEL SECURITY;
ALTER TABLE communication_log_contact FORCE ROW LEVEL SECURITY;
CREATE POLICY communication_log_contact_isolation ON communication_log_contact
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

-- Least privilege: rows are added and changed; a removal is a change of status. Nothing is ever deleted.
GRANT SELECT, INSERT, UPDATE ON follow_up TO app_runtime;
GRANT SELECT, INSERT, UPDATE ON follow_up_contact TO app_runtime;
GRANT SELECT, INSERT, UPDATE ON communication_log TO app_runtime;
GRANT SELECT, INSERT, UPDATE ON communication_log_contact TO app_runtime;
