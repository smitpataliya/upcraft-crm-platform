# 04 — Data Model

PostgreSQL 16+. Conventions first, then the tables by module. This is a design, not a migration; the real DDL is written as Flyway files after approval, and each table is checked with the schema tools at that time.

## 1. Conventions (apply to every tenant-owned table)

| Rule | Detail |
|---|---|
| Primary key | `id uuid` generated as **UUIDv7** |
| Tenant | `tenant_id uuid not null`, first column of every index, RLS policy on it |
| Audit columns | `created_at`, `updated_at` (timestamptz, UTC), `created_by`, `updated_by` |
| Concurrency | `version bigint` for optimistic locking (two people editing a lead) |
| Delete | `deleted_at timestamptz null` (soft delete) on business data; hard-delete job for erasure requests |
| Enums | `text` + check constraint (easier to evolve than native enums) |
| Flexible fields | `custom_fields jsonb` on business, contact, inquiry, lead, deal, with definitions in `custom_field_definition` (phase 2) |
| Money | `numeric(14,2)` + `currency char(3)` |
| Naming | `snake_case`, singular table names |

## 2. Entity map

```mermaid
erDiagram
  TENANT ||--o{ TENANT_MEMBERSHIP : has
  APP_USER ||--o{ TENANT_MEMBERSHIP : joins
  TENANT ||--o{ BUSINESS : owns
  BUSINESS ||--o{ CONTACT : has
  BUSINESS ||--o{ LEAD : has
  BUSINESS ||--o{ DEAL : has
  INQUIRY |o--o| LEAD : "converts to"
  LEAD |o--o| DEAL : "converts to"
  PIPELINE ||--o{ PIPELINE_STAGE : has
  DEAL }o--|| PIPELINE_STAGE : "is in"
  DEAL ||--o{ DEAL_LINE_ITEM : has
  PRODUCT ||--o{ DEAL_LINE_ITEM : "priced as"

  INQUIRY ||--o{ FOLLOW_UP : "parent"
  LEAD ||--o{ FOLLOW_UP : "parent"
  DEAL ||--o{ FOLLOW_UP : "parent"
  FOLLOW_UP }o--o{ CONTACT : with
  COMMUNICATION_LOG }o--o{ CONTACT : with
  MESSAGE }o--o| MESSAGE_TEMPLATE_VERSION : "rendered from"
  MESSAGE_TEMPLATE ||--o{ MESSAGE_TEMPLATE_VERSION : versions
  SENDER_ACCOUNT ||--o{ MESSAGE : "sent via"
  HISTORY_EVENT }o--|| TENANT : in
```

Engagement tables (`follow_up`, `communication_log`, `message`, `note`, `attachment`, `assignment`, `history_event`) all carry `(parent_type, parent_id)` (`INQUIRY`, `LEAD`, `DEAL`, `TICKET`, `BUSINESS`) instead of separate foreign keys per parent. See architecture section 4.

Added 14-12-2026: tickets (section 3.6), master data (`master_type`, `master_item`, geography, products, doc 09) and role-page access (doc 10) replace `lookup_value` and `role_permission` below.

## 3. Tables

### 3.1 Platform and identity

| Table | Key columns |
|---|---|
| `tenant` | name, slug, status (TRIAL, ACTIVE, SUSPENDED), plan_id, timezone, default_currency, locale |
| `tenant_domain` / `tenant_branding` | host name, logo key, primary colour, favicon (phase 2) |
| `plan`, `subscription`, `usage_counter` | seats, contacts, messages per month, feature flags (phase 3) |
| `app_user` (global) | email unique, password_hash (Argon2id), full_name, mfa_secret_enc, status |
| `tenant_membership` | tenant_id, user_id, role_id, status, last_login_at |
| `page` (global registry) | code (`LEADS`), group, name, sort_order, admin_only |
| `role` | tenant_id, name, description, is_system (true only for ADMIN), access_version |
| `role_page_access` | role_id, page_code, can_read, can_write (check: write ⇒ read). Admin's row set is implicit. |
| `api_key` | tenant_id, name, key_prefix, key_hash, scopes[], allowed_origins[], expires_at, revoked_at, last_used_at |
| `refresh_token` | user_id, family_id, token_hash, expires_at, rotated_at, revoked_at |

### 3.2 CRM core

| Table | Key columns |
|---|---|
| `master_type` (global) | code, name, category_required, categories[], supports_parent, supports_color, attribute_schema jsonb, is_system |
| `master_item` | tenant_id, type_code, code, label, category (workflow category), color, sort_order, parent_id, attributes jsonb, is_system, is_active. Unique `(tenant_id, type_code, code)`. Seeded per tenant on signup. Replaces every hard-coded list (22 masters, see doc 09). |
| `geo_country`, `geo_state`, `geo_city` (global, no tenant_id) | ISO code, name, parent; tenants may add a missing city as a tenant-owned row |
| `business` | name, type_id, website, email, phone_primary, phone_secondary, address_line, city, state, country, industry, services, code, external_ref (ERP id), status, owner_user_id, custom_fields |
| `contact` | business_id, full_name, title (role), email, phone, linkedin_url, responsibility, remarks, working_hours_start/end, is_active, email_unsubscribed, traits text[], preferred_channel, custom_fields |
| `inquiry` | number (per-tenant sequence, formatted `INQ-000136`), source (`WEBSITE_API`, `MANUAL`, `IMPORT`), requester_name/email/phone, company_name, business_id (nullable until matched), query_type_id, subject, message, status (NEW, ASSIGNED, IN_PROGRESS, CONVERTED, CLOSED), source_meta jsonb (page URL, UTM, user-agent, ip hash), idempotency_key, converted_lead_id |
| `inquiry_number_seq` | tenant_id, next_value (row-locked increment, gap-free per tenant) |
| `lead` | title, business_id, status_id, interest_level (HOT, WARM, COLD, NOT_INTERESTED, UNKNOWN), description, source_inquiry_id, converted_deal_id, cancel_reason; denormalised `last_contacted_at`, `last_channel`, `contact_count`, `next_follow_up_at` for fast list filters |
| `pipeline`, `pipeline_stage` | tenant_id, name; stage: name, sort_order, probability, kind (OPEN, WON, LOST), color. Several pipelines per tenant supported. |
| `deal` | title, business_id, source_lead_id, pipeline_id, stage_id, value, currency, probability, expected_close_on, closed_at, status (OPEN, WON, LOST, CANCELLED), lost_reason_id, archived_at |
| `product` | structured master: name, code, group, description, unit price, currency, is_active (used by deals and tickets; phase 1) |
| `deal_line_item` | deal_id, product_id, quantity, unit_price, discount (phase 2) |

### 3.2a Tickets

| Table | Key columns |
|---|---|
| `ticket` | number (`TCK-00148`, per-tenant sequence), requester_name/email/phone (snapshot), contact_id and business_id (nullable, matched by email), product_id, category_id, priority_id, status_id (master items), subject, description, source (`WEBSITE_API`, `MANUAL`, `SYSTEM`), fingerprint, occurrence_count, assigned_to, first_response_at, resolved_at, closed_at, sla_response_due_at, sla_resolution_due_at, source_meta jsonb, idempotency_key |
| `ticket_number_seq` | tenant_id, next_value (row-locked increment) |

Replies are `message` rows, internal comments are `note` rows, files are `attachment` rows, all with `parent_type = TICKET`.

### 3.3 Engagement (shared by inquiry, lead, deal)

| Table | Key columns |
|---|---|
| `assignment` | parent_type, parent_id, user_id, role (RESPONSIBLE, COLLABORATOR), assigned_at, assigned_by, unassigned_at. Active rows = "Active Assignees"; all rows = "Assignment History". |
| `follow_up` | parent_type, parent_id, subject, description, mode_id, scheduled_at, status (SCHEDULED, COMPLETED, RESCHEDULED, CANCELLED), outcome_id, completed_at/by, completion_note, assigned_to, reminder_at, source (MANUAL, SYSTEM). "Overdue" is computed (`status=SCHEDULED and scheduled_at < now()`), not stored. |
| `follow_up_contact`, `communication_log_contact` | many-to-many to `contact` |
| `communication_log` | parent, type_id, direction (INBOUND, OUTBOUND), subject, agenda, started_at, duration_minutes, outcome_id, comment, logged_by, follow_up_id (nullable), message_id (nullable) |
| `message` | parent, channel, direction, subject, body_rendered, body_format (TEXT, HTML), to/cc/bcc jsonb, template_version_id, variables_used jsonb, sender_account_id, send_mode (PROVIDER, MANUAL_LOGGED), status (QUEUED, SENT, DELIVERED, FAILED, BOUNCED, OPENED), provider_message_id, error, sent_by, sent_at |
| `message_attachment`, `attachment` | file storage key, name, size, content type, sha-256, uploaded_by |
| `note` | parent, body, pinned |
| `history_event` | parent_type, parent_id, event_type, summary, actor_user_id, payload jsonb, ref_type, ref_id (link to the follow-up, log or message), occurred_at. **Append-only**, partitionable by month when large. |

Key index: `(tenant_id, parent_type, parent_id, occurred_at desc)` on `history_event`; the same prefix on every engagement table.

### 3.4 Templates and sending

| Table | Key columns |
|---|---|
| `message_template` | name, channel, category, sequence_no, language, is_system, is_active, current_version, created_by |
| `message_template_version` | template_id, version, subject, body, variable_names[]. **Immutable.** |
| `sender_account` | tenant_id, display_name, from_address, provider (SMTP, SES, GMAIL_OAUTH), host, port, username, secret_ciphertext, secret_key_id, daily_limit, verified_at, is_default |
| `email_suppression` | **Parked with campaigns**; not created now. Until then only `contact.email_unsubscribed` is honoured. |
| `notification_rule` | event_type (`InquiryReceived`, `FollowUpOverdue`…), channel, sender_account_id, template_id, recipients jsonb, is_active |

### 3.5 Integration and operations

| Table | Key columns |
|---|---|
| `outbox_event` | aggregate_type/id, event_type, payload jsonb, status (PENDING, DONE, FAILED), attempts, next_attempt_at, last_error |
| `webhook_endpoint`, `webhook_delivery` | URL, secret, event types; delivery attempts (phase 2) |
| `audit_log` | entity_type, entity_id, action, changes jsonb (before/after), actor, ip, request_id |
| `import_job` | CSV/Excel import of businesses and contacts (phase 2) |

## 4. Row-Level Security pattern (every tenant table)

```sql
ALTER TABLE lead ENABLE ROW LEVEL SECURITY;
ALTER TABLE lead FORCE  ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON lead
  USING      (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.tenant_id', true), '')::uuid);
```

If the setting is missing, `NULLIF(...)` yields NULL, the comparison is never true, and the query returns zero rows.

## 5. Performance notes

- Lists filter by `(tenant_id, status_id, created_at desc)`, `(tenant_id, next_follow_up_at)`; add partial indexes for open items.
- Search: start with `pg_trgm` GIN indexes on names and emails; move to a search engine only if measurements demand it.
- The lead's denormalised summary columns are updated in the same transaction as the engagement write (same idea as agency-os, now behind one service).
- Timeline pagination is keyset-based (`occurred_at, id`), not offset.
