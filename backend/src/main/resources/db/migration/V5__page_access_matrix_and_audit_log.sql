-- V5: the page-access matrix (ADR-0012) and the append-only audit log (doc 04, doc 10 rule 11).
--
--   page              global registry of the pages a role can be given access to (read-only for the application)
--   role_page_access  one row per (role, page): can_read, can_write; per business, Row-Level Security enforced
--   audit_log         append-only record of security-relevant changes; the application can add and read rows,
--                     never change or delete them
--
-- The system ADMIN role has no rows in role_page_access: the application treats it as having every page.
-- A page flagged admin_only can never be granted to another role; a trigger enforces that even for plain SQL.

CREATE TABLE page (
    code        varchar(60)  PRIMARY KEY,
    page_group  varchar(30)  NOT NULL,
    name        varchar(100) NOT NULL,
    description varchar(300) NOT NULL,
    sort_order  integer      NOT NULL,
    admin_only  boolean      NOT NULL DEFAULT false,
    CONSTRAINT uq_page_sort_order UNIQUE (sort_order)
);

INSERT INTO page (code, page_group, name, description, sort_order, admin_only) VALUES
    ('DASHBOARD',            'CRM',         'Dashboard',                       'Summary figures and follow-ups due',                          10, false),
    ('INQUIRIES',            'CRM',         'Inquiries',                       'Incoming inquiries before they become leads',                 20, false),
    ('LEADS',                'CRM',         'Leads',                           'Qualified prospects being worked',                            30, false),
    ('DEALS',                'CRM',         'Deals',                           'Open deals moving through the pipeline',                      40, false),
    ('ARCHIVED_DEALS',       'CRM',         'Archived deals',                  'Won, lost and closed deals',                                  50, false),
    ('BUSINESSES',           'CRM',         'Businesses',                      'Customer and prospect organizations',                         60, false),
    ('CONTACTS',             'CRM',         'Contacts',                        'People at those organizations',                               70, false),
    ('SUPPORT_TICKETS',      'SUPPORT',     'Support tickets',                 'Support requests and their handling',                         80, false),
    ('MESSAGE_TEMPLATES',    'MESSAGING',   'Message templates',               'Reusable message texts with variables',                       90, false),
    ('BUSINESS_TYPES',       'MASTER_DATA', 'Business types',                  'Master list of business types',                              100, false),
    ('SERVICES',             'MASTER_DATA', 'Services',                        'Master list of services',                                    110, false),
    ('QUERY_TYPES',          'MASTER_DATA', 'Query types',                     'Master list of inquiry query types',                         120, false),
    ('LEAD_STATUSES',        'MASTER_DATA', 'Lead statuses',                   'Master list of lead statuses',                               130, false),
    ('LEAD_SOURCES',         'MASTER_DATA', 'Lead sources',                    'Master list of lead sources',                                140, false),
    ('PIPELINES_AND_STAGES', 'MASTER_DATA', 'Pipelines and stages',            'Deal pipelines and their stages',                            150, false),
    ('FOLLOW_UP_LISTS',      'MASTER_DATA', 'Follow-up and communication lists', 'Follow-up modes and communication lists',                  160, false),
    ('CONTACT_LISTS',        'MASTER_DATA', 'Contact lists',                   'Master lists used on contacts',                              170, false),
    ('TICKET_LISTS',         'MASTER_DATA', 'Ticket lists',                    'Master lists used on support tickets',                       180, false),
    ('PRODUCTS_AND_SERVICES','MASTER_DATA', 'Products and services',           'Catalogue of what the business sells',                       190, false),
    ('GEOGRAPHY',            'MASTER_DATA', 'Geography',                       'Countries, states and cities',                               200, false),
    ('USERS',                'SETTINGS',    'Users',                           'Invite, change role and disable members',                    210, true),
    ('ROLES_AND_ACCESS',     'SETTINGS',    'Roles and access',                'Create roles and set read and write per page',               220, true),
    ('API_KEYS',             'SETTINGS',    'API keys and integrations',       'Keys for the public API and integrations',                   230, true),
    ('SENDER_ACCOUNTS',      'SETTINGS',    'Sender accounts',                 'Email accounts messages are sent from',                      240, false),
    ('NOTIFICATION_RULES',   'SETTINGS',    'Notification rules',              'Who is notified about what',                                 250, false),
    ('AUDIT_LOG',            'SETTINGS',    'Audit log',                       'Record of security-relevant changes',                        260, false),
    ('BUSINESS_SETTINGS',    'SETTINGS',    'Business settings',               'Name, address and other settings of the business',           270, false);

CREATE TABLE role_page_access (
    id                uuid         PRIMARY KEY,
    tenant_id         uuid         NOT NULL REFERENCES tenant (id),
    role_id           uuid         NOT NULL,
    page_code         varchar(60)  NOT NULL REFERENCES page (code),
    can_read          boolean      NOT NULL DEFAULT false,
    can_write         boolean      NOT NULL DEFAULT false,
    created_at        timestamptz  NOT NULL DEFAULT now(),
    created_by        varchar(100),
    updated_at        timestamptz  NOT NULL DEFAULT now(),
    updated_by        varchar(100),
    deleted_at        timestamptz,
    deleted_by        varchar(100),
    status            smallint     NOT NULL DEFAULT 1,
    audit_tracker_id  varchar(64),
    version           bigint       NOT NULL DEFAULT 0,
    -- A role can only carry matrix rows of its own business.
    CONSTRAINT fk_role_page_access_role FOREIGN KEY (role_id, tenant_id) REFERENCES role (id, tenant_id),
    CONSTRAINT uq_role_page_access UNIQUE (role_id, page_code),
    -- Doc 10 rule 5: write implies read.
    CONSTRAINT ck_role_page_access_write_needs_read CHECK (NOT can_write OR can_read)
);

ALTER TABLE role_page_access ENABLE ROW LEVEL SECURITY;
ALTER TABLE role_page_access FORCE ROW LEVEL SECURITY;
CREATE POLICY role_page_access_isolation ON role_page_access
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

-- Doc 10 rule 4 and ADR-0012: a page flagged admin_only (Users, Roles and access, API keys) can only be given to
-- the system role. An ordinary trigger (not SECURITY DEFINER): it runs with the caller's rights, which can read page
-- and role. It protects every write path, including a future one that forgets the check in the application.
CREATE FUNCTION enforce_admin_only_pages() RETURNS trigger
    LANGUAGE plpgsql
    SET search_path = pg_catalog, pg_temp
AS $$
BEGIN
    IF (NEW.can_read OR NEW.can_write)
       AND EXISTS (SELECT 1 FROM public.page p WHERE p.code = NEW.page_code AND p.admin_only)
       AND NOT EXISTS (SELECT 1 FROM public.role r
                        WHERE r.id = NEW.role_id AND r.tenant_id = NEW.tenant_id AND r.is_system) THEN
        RAISE EXCEPTION 'page % can only be granted to the system role', NEW.page_code
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END
$$;

CREATE TRIGGER trg_role_page_access_admin_only
    BEFORE INSERT OR UPDATE ON role_page_access
    FOR EACH ROW EXECUTE FUNCTION enforce_admin_only_pages();

-- Append-only: no updated_at, deleted_at or version columns, because a row is never changed (the workspace rule of
-- eight audit columns on every table does not fit a log that must not change; recorded in ADR-0012).
CREATE TABLE audit_log (
    id             uuid         PRIMARY KEY,
    tenant_id      uuid         NOT NULL REFERENCES tenant (id),
    actor_user_id  uuid         REFERENCES app_user (id),
    action         varchar(60)  NOT NULL,
    entity_type    varchar(60)  NOT NULL,
    entity_id      uuid,
    changes        jsonb        NOT NULL DEFAULT '{}'::jsonb,
    request_id     varchar(64),
    occurred_at    timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_log_tenant_time ON audit_log (tenant_id, occurred_at DESC);
CREATE INDEX idx_audit_log_entity ON audit_log (tenant_id, entity_type, entity_id);

ALTER TABLE audit_log ENABLE ROW LEVEL SECURITY;
ALTER TABLE audit_log FORCE ROW LEVEL SECURITY;
CREATE POLICY audit_log_isolation ON audit_log
    USING (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
    WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);

-- Least privilege for the runtime role. Nothing here is ever deleted; roles and matrix rows are soft-deleted or
-- updated, and the audit log can only be added to and read.
GRANT SELECT ON page TO app_runtime;
GRANT SELECT, INSERT ON audit_log TO app_runtime;
GRANT SELECT, INSERT ON role_page_access TO app_runtime;
GRANT UPDATE (can_read, can_write, status, deleted_at, deleted_by, updated_at, updated_by, audit_tracker_id, version)
    ON role_page_access TO app_runtime;
-- Roles: only the columns a role edit, a matrix edit and a soft delete change.
GRANT UPDATE (name, description, access_version, status, deleted_at, deleted_by, updated_at, updated_by,
              audit_tracker_id, version)
    ON role TO app_runtime;
