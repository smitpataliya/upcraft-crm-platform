# 03 — Architecture

Status: **proposed**, awaiting your approval. Decisions that are hard to reverse have their own ADR in `docs/decisions/`.

---

## 1. Architecture at a glance

```mermaid
flowchart LR
  subgraph Clients
    SPA[Web app<br/>React SPA]
    SITE[upcraft.tech<br/>contact form]
    EXT[3rd-party systems<br/>webhooks / API]
  end

  subgraph Edge
    NGINX[Reverse proxy / CDN<br/>TLS, static files, rate limit]
  end

  subgraph Backend["Spring Boot modular monolith (one deployable)"]
    API[REST API /api/v1<br/>session + JWT]
    PUB[Public API /public/v1<br/>API-key auth]
    MODS[Domain modules<br/>iam · tenant · business · contact · inquiry · lead · deal · ticket<br/>engagement · master · template · messaging · audit · integration]
    JOBS[Background workers<br/>outbox relay · email sender · reminders]
  end

  subgraph Data
    PG[(PostgreSQL<br/>shared schema + RLS)]
    OBJ[(S3-compatible storage<br/>attachments)]
    REDIS[(Redis - later<br/>cache, rate-limit)]
  end

  SMTP[SMTP / email provider<br/>per-tenant sender account]
  WA[WhatsApp provider<br/>optional, later]

  SPA --> NGINX --> API
  SITE --> NGINX --> PUB
  EXT --> NGINX --> PUB
  API --> MODS
  PUB --> MODS
  MODS --> PG
  MODS --> OBJ
  JOBS --> PG
  JOBS --> SMTP
  JOBS -.-> WA
  MODS -.-> REDIS
```

### 1.1 Style: modular monolith, not microservices

| Option | Verdict |
|---|---|
| **Modular monolith** (one Spring Boot app, strict module boundaries enforced by Spring Modulith + ArchUnit tests) | **Chosen.** One deploy, one database transaction across a lead conversion, easy local dev, still splittable later because modules only talk through their public API and domain events. |
| Microservices | Rejected. Needs a platform team, distributed transactions and tracing before you have a single customer. No scaling driver today. |
| Plain layered monolith (no module rules) | Rejected. Turns into a big ball of mud, and a sellable product lives for years. |

Evidence that would change this: a module with very different scaling (for example bulk email at hundreds of thousands per hour) can be extracted behind its existing event interface.

---

## 2. Multi-tenancy (the most important decision)

Full reasoning in `decisions/ADR-0002-multi-tenancy.md`. Summary:

| Model | Isolation | Ops cost at 100s of tenants | Verdict |
|---|---|---|---|
| Database per tenant | Strongest | Very high (migrations × N, connection pools, backups) | Offer later as an enterprise upgrade |
| Schema per tenant | Strong | High (migrations × N, catalog bloat) | Rejected |
| **Shared schema + `tenant_id` + PostgreSQL Row-Level Security** | Strong when done in two layers | Low | **Chosen** |

### 2.1 Two independent safety layers

1. **Application layer:** every tenant-owned entity carries Hibernate `@TenantId`, so every JPA query gets `tenant_id = :current` appended and every insert is stamped automatically.
2. **Database layer:** every tenant table has `ENABLE ROW LEVEL SECURITY` and `FORCE ROW LEVEL SECURITY` with the policy `tenant_id = current_setting('app.tenant_id')::uuid`. This catches what layer 1 cannot: native SQL, reports, a forgotten filter, a future developer's mistake.

Rules that make layer 2 real (these are the usual ways RLS silently fails):

- The application connects as a **non-owner, non-superuser role** (`app_runtime`). A separate `app_migrator` role owns the tables and runs Flyway. Owners and superusers bypass RLS.
- The tenant id is set **per transaction** with `SELECT set_config('app.tenant_id', :id, true)` (transaction-local), never per connection, because connections are pooled and reused.
- If `app.tenant_id` is unset, the policy returns **zero rows**, not all rows (fail closed).
- Background jobs and the public API set the tenant explicitly from the outbox row or API key. A small number of platform-admin operations use a dedicated role with a documented allow-list.
- An integration test (Testcontainers) creates two tenants and asserts that tenant A can never read, update or delete tenant B's rows through each repository, through native queries, and through the public API.

### 2.2 How the current tenant is resolved

```mermaid
sequenceDiagram
  participant B as Browser
  participant F as TenantFilter
  participant S as Service (@Transactional)
  participant D as PostgreSQL
  B->>F: GET /api/v1/leads (access token with tenant_id claim)
  F->>F: validate token, read tenant_id, put in TenantContext
  F->>S: continue
  S->>D: BEGIN; set_config('app.tenant_id', tenant, true)
  S->>D: SELECT ... (RLS + @TenantId both apply)
  S->>D: COMMIT (setting is discarded)
```

Public API: tenant comes from the API key row, never from the request body.

### 2.3 Identity model

- `app_user` is a **global identity** (one login, one password).
- `tenant_membership` links a user to a tenant with a role. A consultant can belong to several tenants and pick one after login.
- Tenant-scoped **roles with a per-page Read/Write matrix** (pages are a code-defined registry, roles and their matrix are data). The buyer of a business is created as its **Admin**; the Admin creates other roles. Details in `10-roles-and-access.md`.
- Per-tenant sub-domain (`acme.yourproduct.com`) and logo/colour branding in a later phase; the data model has room for it from day one (`tenant_domain`, `tenant_branding`).

---

## 3. Domain modules

Each module is a top-level package with `api` (what others may call), `internal` (hidden), and its own tables. Cross-module access is by calling the other module's `api` or by publishing/listening to domain events — never by touching another module's tables.

| Module | Owns | Notes |
|---|---|---|
| `platform` | tenant, plan, subscription, tenant settings, feature flags | Platform admin only |
| `iam` | user, membership, role, page registry, role-page access (read/write), API keys, refresh tokens, MFA | Spring Security; doc 10 |
| `business` | business (organization), type, address | The thing created first |
| `contact` | contact, traits, unsubscribe flag | Belongs to a business |
| `inquiry` | inquiry, numbering, conversion | Public intake + internal handling |
| `lead` | lead, status, interest, cancel | |
| `deal` | pipeline, stage, deal, line items, archive | |
| `master` | master types and items (all dropdown/status lists), geography, products/services, pipelines | Doc 09; replaces the earlier `catalog` and `config` lookups |
| `ticket` | ticket, numbering, status/priority rules, public support intake | Doc 08; uses the engagement engine with `parent_type = TICKET` |
| `engagement` | follow-up, communication log, note, attachment, assignment | **Shared by inquiry, lead and deal** (section 4) |
| `history` | history events (timeline) | Written by listeners, read by one API |
| `template` | message template + immutable versions, variable registry, renderer | |
| `messaging` | message (sent/received), sender accounts, channel providers, suppression list | Email now; WhatsApp optional later |
| `notification` | notification rules ("when X happens, email Y") | |
| `integration` | public API, webhooks, outbox | |
| `audit` | field-level audit log | Compliance, not UX |
| `dashboard` | KPI tiles and counts for the home page | Read-only SQL. The **Reports page is parked**; no report/export module for now. |
| `config` | custom field definitions (phase 2); simple lookups now live in `master` | |

---

## 4. The shared engagement engine (your "same architecture for inquiry, lead and deal")

The requirement: inquiry, lead and deal pages must all offer follow-ups, communication logs, emails, notes, attachments, responsible persons and a history timeline, with identical behaviour.

**Design: a polymorphic parent reference.** Every engagement row carries `parent_type` (`INQUIRY | LEAD | DEAL | TICKET | BUSINESS`) and `parent_id`.

| Option | Verdict |
|---|---|
| Separate tables per parent (`lead_follow_up`, `deal_follow_up`, `inquiry_follow_up`) | Rejected: 3 copies of every table, service and screen; the exact duplication that makes behaviour drift apart |
| One nullable FK per parent on each table (`lead_id`, `deal_id`, `inquiry_id` + check constraint) | Strong integrity, but adding a parent type means altering every engagement table |
| **`parent_type` + `parent_id`, validated in one service** | **Chosen.** One implementation, one UI component set. Cost: no database foreign key to the parent. Mitigation: a single `EngagementParentResolver` checks that the parent exists in the current tenant on every write, plus a nightly orphan-check job. |

Frontend mirror: one `<EngagementPanel parentType parentId />` component renders Follow-ups / Communication log / Email / Notes / Attachments / Responsible persons / Timeline for all three pages.

### 4.1 Conversion keeps history (Inquiry → Lead → Deal)

`lead.source_inquiry_id` and `deal.source_lead_id` record the lineage. The timeline query for a deal returns its own events **plus its ancestors' events** (lead, inquiry), each tagged with its origin. So when a lead becomes a deal, the full story is still on one screen. Conversion is one transaction: create the child, copy responsible persons, link, set the parent to `CONVERTED`, write history events.

### 4.2 Follow-up versus communication log versus message

| Concept | Meaning | Example |
|---|---|---|
| **Follow-up** | Planned, future | "Call Dr. Shah on 16 Dec 3pm" |
| **Communication log** | Something that happened, any channel, usually manual | "Spoke 12 min, outcome Interested" |
| **Message** | An actual message body that was sent or received, with delivery status | The rendered email or WhatsApp text |

Completing a follow-up with an outcome creates a communication-log row (as Market Access appears to do). Sending a message from a template creates a `message` row and, automatically, a communication-log row that points at it. The timeline shows all of this as one story.

---

## 5. History and audit (what you called "history table")

Two separate things, deliberately:

| | `history_event` (timeline) | `audit_log` |
|---|---|---|
| Audience | Sales users | Admins, compliance |
| Content | Human summary: "Follow-up completed, outcome Connected" + structured payload + link to the message | Field-level before/after diff, IP, request id |
| Mutable? | Append-only | Append-only |
| Written by | Domain-event listeners in the same transaction as the change | A JPA/Envers-style listener |

Message history specifically: the `message` table stores the **rendered body as sent**, the **template id and template version**, the **variable values used**, channel, provider message id, status (QUEUED → SENT → DELIVERED / FAILED / BOUNCED, optionally OPENED), error text, who sent it and when. Templates are versioned and immutable, so you can always answer "what exact text did we send, from which template version".

---

## 6. Message templates

- Fields: name, channel (EMAIL, WHATSAPP, SMS, INSTAGRAM_DM, CALL_SCRIPT), category, **`sequence_no`** (the 1st, 2nd, 3rd, 4th message — a real column, replacing the name-guessing in agency-os), subject (email only), body, language, active flag, system flag (seeded defaults, tenant can clone but not edit).
- **Variables** `{{business.name}}`, `{{contact.firstName}}`, `{{lead.title}}`, `{{deal.value}}`, `{{user.name}}`, `{{tenant.name}}`, plus custom fields. The allowed variables per context come from a **registry in code**; the editor shows them as insert-chips and warns about unknown ones.
- **Safe rendering:** a logic-less engine (Handlebars/Mustache style) with HTML escaping for email. Not SpEL, not Thymeleaf expressions on user-authored text (template injection risk).
- **Versioning:** each save creates `message_template_version`; messages reference the version used.
- **Preview** endpoint renders against a chosen real record before sending.
- **Channels without an API** (manual WhatsApp / Instagram today): "Copy / Open chat" button renders the text, opens `wa.me` or the Instagram link, and logs a `message` with `send_mode = MANUAL_LOGGED`. This keeps the history complete without any provider.
- WhatsApp via a provider is a later, optional, per-tenant integration behind the `MessageChannelProvider` interface. Your earlier decision for the storefront products was to avoid Meta's API and use apitxt.com later; the same default is assumed here (see open questions).

---

## 7. Inquiry intake from upcraft.tech (external API + email)

```mermaid
sequenceDiagram
  participant V as Visitor
  participant W as upcraft.tech form
  participant P as Public API /public/v1/inquiries
  participant DB as PostgreSQL
  participant O as Outbox worker
  participant M as SMTP (sender account)
  V->>W: submits contact form
  W->>P: POST + X-Api-Key + Idempotency-Key (+ CAPTCHA token)
  P->>P: key -> tenant, scope check, origin check, rate limit, validate
  P->>DB: ONE transaction: inquiry (NEW) + history_event + outbox(InquiryReceived)
  P-->>W: 201 {id, number: INQ-000136}
  O->>DB: poll outbox (SKIP LOCKED)
  O->>M: notification email to configured recipient(s)
  O->>DB: write message row on the inquiry, mark outbox done
  Note over O,M: SMTP down? retry with backoff. The form submission already succeeded.
```

Why this shape:

- **The website call never depends on SMTP.** The inquiry is saved first; email is a retried background job (transactional outbox). Losing an inquiry because Gmail was slow is the worst failure here.
- **Idempotency:** `Idempotency-Key` header (or a hash of email + message + minute) prevents double inquiries on double-click or retry.
- **Notification rule** is data, not code: "on `InquiryReceived` send template X to `smitsoni004@gmail.com` from sender account Y". Another tenant sets their own.
- **Optional auto-reply** to the visitor, using a template, off by default.
- **Sender account:** per-tenant `sender_account` (SMTP host/port/user + secret). Secrets are **encrypted at rest** (AES-GCM, data key from an environment-provided master key or a cloud KMS), never logged, never returned by the API.
- **Gmail caveat:** Gmail SMTP needs an *app password* (2-step verification on) or OAuth2, and has daily sending limits. Fine for inquiry notifications; for customer marketing volume use a transactional provider (SES, Postmark, Resend) behind the same `SenderAccount` abstraction.
- **Where the API key lives:** upcraft.tech is a static React site, so a key in the browser is visible to anyone. Mitigation: a **publishable key limited to the single scope `inquiries:create`**, with an origin allow-list, rate limit and CAPTCHA (Cloudflare Turnstile). It is the same model as Stripe's publishable key. If you prefer zero exposure, call the API from a tiny server-side function instead.

---

### 7.1 Support requests from upcraft.tech

The Support page uses the same public-API pattern (publishable scoped key, outbox, notification rules) and creates a **ticket** instead of an inquiry. See `08-support-and-ticketing.md`.

### 7.2 Parked scope (owner decision 14-12-2026)

The **Campaigns, Mail approvals, Planner and Reports** pages are parked. (Update 14-12-2026: Bulk Mail is **not** parked; it is in scope as a simple bulk send over the outbox and message table, to be designed in Phase 0.) Nothing is designed, built or tested for them now, and they have no rows in the access matrix. The architecture keeps room for them (page registry, outbox, message table), so adding them later needs no rework.

## 8. Security

| Area | Decision |
|---|---|
| Authentication | Email + password (Argon2id), short-lived access token (≈15 min) + rotating refresh token in an `HttpOnly; Secure; SameSite` cookie; refresh-token reuse detection; account lockout and rate limiting; TOTP MFA in phase 2; OIDC/SAML SSO as an enterprise add-on |
| Authorization | **Page-level Read/Write per role** (`@RequiresAccess(page, level)` checked by one method-security component, cache keyed by role access version); Admin always full access; last-admin protection; tenant isolation applies before roles. See `10-roles-and-access.md` |
| API keys | Random 256-bit, shown once, stored as hash, prefix kept for lookup, scopes, expiry, revocation, last-used |
| Input | Bean Validation on every DTO; allow-list sort/filter fields; parameterised queries only; HTML sanitised on rich-text bodies (OWASP Java HTML Sanitizer) |
| Secrets | Never in git or logs; per-tenant secrets encrypted; app config via environment |
| Transport/Headers | TLS, HSTS, CSP, CORS allow-list per environment |
| Data protection | PII minimised in logs, soft delete + hard-delete job, per-tenant **export** and **erasure** endpoints (GDPR / India DPDP readiness), backups encrypted |
| Abuse | Rate limiting (Bucket4j; Redis once there is more than one instance), request size limits, CAPTCHA on public forms |
| Supply chain | Dependency scanning (OWASP Dependency-Check or Dependabot), pinned versions |

---

## 9. Reliability and background work

- **Transactional outbox** table written in the same transaction as the business change; a relay publishes in-process events and triggers email, webhooks and notifications.
- Worker claims rows with `FOR UPDATE SKIP LOCKED` → safe with many instances. Retries with exponential backoff, dead-letter state, and an admin screen for failed jobs.
- Scheduled jobs (follow-up reminders, overdue digests, orphan check) through **JobRunr** or **db-scheduler**, which keep their schedule in PostgreSQL, so no separate broker is needed.
- Kafka/RabbitMQ are deliberately **not** in phase 1. The outbox keeps the door open: swap the relay target later without changing domain code.

---

## 10. Observability and operations

- Structured JSON logs carrying `tenant_id`, `user_id`, `request_id`, `trace_id`.
- Micrometer metrics → Prometheus/Grafana; OpenTelemetry tracing; Spring Actuator health (liveness/readiness) and a `/metrics` endpoint behind auth.
- Environments: local (Docker Compose: Postgres, MinIO, MailHog), staging, production. Flyway migrations run by the pipeline with the `app_migrator` role, not by the app.
- Zero-downtime-safe migrations only (expand → migrate → contract). Backups with point-in-time recovery; restore drill before first paying customer.

---

## 11. Technology stack (backend and platform)

| Concern | Choice | Reason / alternative considered |
|---|---|---|
| Language/runtime | **Java 21 LTS** | Workspace standard is 17/21. Virtual threads available. |
| Framework | **Spring Boot 4.0.x** (verify the latest patch when scaffolding; 3.5.x is the fallback if a library lags) | Workspace standard |
| Build | Maven + wrapper | Workspace rules cover both; Maven is the more common in the existing backend |
| Modularity | Spring Modulith + ArchUnit | Enforces the module rules in tests |
| Database | **PostgreSQL 16+** | Row-Level Security, JSONB, partial indexes. *This changes from MySQL used by agency-os.* |
| Persistence | Spring Data JPA / Hibernate (`@TenantId`), Specifications or Querydsl for filters, plain SQL/jOOQ for reports | |
| Migrations | **Flyway**, versioned, no swallowed errors | Workspace rule: every schema change is a migration |
| IDs | **UUIDv7** (time-ordered) | Index-friendly, non-guessable, merge-safe |
| Mapping | MapStruct; entities never returned from controllers | Workspace rule |
| API docs | springdoc OpenAPI → generated TypeScript client for the frontend | Contract can't drift |
| Email | Spring Mail / Jakarta Mail behind `SenderAccount` abstraction | |
| Jobs | JobRunr or db-scheduler | |
| Files | S3-compatible object storage (MinIO locally) | |
| Cache / rate limit | Caffeine in-process now; Redis when scaled to >1 instance | |
| Tests | JUnit 5, Testcontainers (real PostgreSQL), ArchUnit, WireMock, Spring Modulith module tests | |
| Packaging | Docker, one image, behind nginx/Traefik; CI via the existing Jenkins/GitHub setup | |

---

## 12. Package layout (backend)

```
backend/
  pom.xml
  src/main/java/<base-package>/
    CrmPlatformApplication.java
    platform/   iam/   business/   contact/   inquiry/   lead/   deal/
    engagement/ history/  template/  messaging/ notification/ integration/
    ticket/     master/    audit/    dashboard/  shared/   (shared = tenant context, ids, errors, paging)
      each module:  api/ (public interface + DTOs + events)   internal/ (web, service, domain, persistence)
  src/main/resources/db/migration/   V001__baseline.sql ...
  src/test/java/...                  module tests, tenant-isolation tests, architecture tests
```
