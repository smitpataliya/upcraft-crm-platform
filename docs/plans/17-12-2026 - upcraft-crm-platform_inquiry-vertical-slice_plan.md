# upcraft-crm-platform - Inquiry vertical slice (master data, engagement core, Inquiry, outbox, public intake) Plan

## Task Level: T3 (new tenant-isolated tables, a public anonymous endpoint with API-key authentication, a background email pipeline)
## Status: In progress. Approved by the owner 17-12-2026 ("Approve, start M1"). M1 is done and committed locally (not pushed): full backend suite 229 tests, 0 failures. M2 to M5 not started.

Companion decisions (all **Proposed**, they become Accepted when this plan is approved): `ADR-0016-master-data-engine.md`, `ADR-0017-engagement-core.md`, `ADR-0018-outbox-worker-and-public-intake.md`.

Sources read for this plan: `docs/02` to `docs/10`, ADR-0001 to ADR-0015, the carry-over plan (17-12-2026), `V1`, `V3`, `V7` migrations, `PageCode`, `TenantTaskRunner`, `AccessGuard`, `RequiresAccess`, the `notification.mail` package, the test class list, `pom.xml`, and the frontend `permissions.ts`. Not read line by line: the IAM and Business service code (only their names and signatures were checked), the Market Access screenshots in doc 01.

## 1. Confirmed Understanding
- **Business goal and user outcome:** a visitor fills the contact form on upcraft.tech; the inquiry is saved at once, a notification email goes to the configured recipient later, and a staff member sees the inquiry in the platform, assigns it, logs follow-ups, communications and notes, sees the history, and closes it. This is the first end-to-end CRM flow and proves the two shared engines (master data, engagement) and the outbox that every later module reuses.
- **In scope (five steps, each its own commits and approval):**
  1. **M1 Master data engine** for simple lists, seeded with five lists: `INQUIRY_STATUS`, `INQUIRY_QUERY_TYPE`, `FOLLOW_UP_MODE`, `COMMUNICATION_TYPE`, `COMMUNICATION_OUTCOME` (ADR-0016).
  2. **M2 Engagement core:** history timeline, notes, follow-ups (create, complete, reschedule, cancel), communication logs, responsible persons, "my follow-ups" queue (ADR-0017).
  3. **M3 Inquiry (internal):** list with filters and KPI summary, manual create, detail, link to a business, assign, status change, close, per-tenant numbering `INQ-000001`.
  4. **M4 Outbox and notification email:** outbox table and relay, minimal `message` record, `notification_rule` (who is told about `InquiryReceived`), plain-text notification email through the environment SMTP (ADR-0018).
  5. **M5 Public intake:** API-key management (Admin), `POST /public/v1/inquiries` with idempotency, honeypot, rate limit, origin allow-list, optional Turnstile (ADR-0018).
- **Out of scope (non-goals):** converting an inquiry to a lead (needs the Lead module; the `converted_lead_id` column is added then); Lead, Deal, Ticket, Templates, Dashboard, Bulk mail; the other 17 master lists and CSV import and export; products, pipelines, geography; business type on Business; attachments and object storage; visitor auto-reply; per-tenant encrypted sender accounts; reminder emails and scheduled jobs; ancestor timeline; webhooks; MFA; the frontend (it gets its own prompt after the OpenAPI snapshot exists); anything on `upcraft.tech` itself (the form and the Support page stay untouched until the owner approves that work).
- **Owner answers (17-12-2026, all defaults):** (1) Option A, the vertical Inquiry slice first. (2) M1 to M5 in one T3 plan, other modules get their own plans. (3) A small database poller with `FOR UPDATE SKIP LOCKED`, no JobRunr. (4) The existing environment SMTP now, per-tenant sender accounts later. (5) Cloudflare Turnstile; allowed origins are configuration until the owner names the deployed host of `Upcraft-tech`.

## 2. Assumptions and Constraints
| Item | Class | Detail |
|---|---|---|
| Workspace rules must be read before any `*.java`, entity or `*.sql` edit, and `testing.md` before tests | CONFIRMED (`CLAUDE.md`) | Done at execution, once per chat. |
| No new dependency without approval | CONFIRMED | This plan adds none: Spring scheduling and mail are in Spring, the rate limiter copies `LoginAttemptLimiter`, the CAPTCHA call uses the JDK HTTP client, no cache. |
| Schema changes only as forward-only Flyway files; the agent never runs them or writes to a database | CONFIRMED | Tests run them on Testcontainers only. |
| Migration numbers **V8 to V11 are tentative** | CONFIRMED risk | The carry-over plan may need `V8` for BP-9 or BP-12. At execution use the next free numbers. |
| `api_key` table and `resolve_api_key_tenant()` already exist but nothing in `src/main` uses them | CONFIRMED (V1, V3, grep) | M5 adds `resolve_api_key()` and the code. |
| Foreign keys on stored generated columns work on PostgreSQL 16 | ASSUMPTION | Test MD-4 proves or disproves it (ADR-0016). |
| A policy `TO app_migrator` applies inside a `SECURITY DEFINER` function owned by `app_migrator` even under `FORCE ROW LEVEL SECURITY` | ASSUMPTION | Test OB-1 proves or disproves it before M4 builds on it (ADR-0018). |
| One application instance in release 1 | ASSUMPTION | The rate limiter is per instance. The worker is safe with several instances (lease claim). |
| A1: `INQUIRY_STATUS` is guarded by the existing `QUERY_TYPES` page | ASSUMPTION | The registry has no inquiry-status page. A new page code would need a migration and a frontend entry; owner may prefer that. |
| A2: follow-up status is a fixed code enum, not a master list | ASSUMPTION | Differs from doc 09 row 12; the overdue logic depends on fixed values. |
| A3: engagement endpoints are nested under the parent | ASSUMPTION | Changes doc 05's flat `PATCH /follow-ups/{id}` (reason in ADR-0017). Doc 05 is updated at M2. |
| A4: a filled honeypot gets a fake `201` and nothing is stored | ASSUMPTION | |
| A5: when CAPTCHA is configured and the check fails or the provider is unreachable, the request is refused | ASSUMPTION | Fail closed; a Turnstile outage then blocks the form. |
| A6: same email and same message within 10 minutes (no key sent) is answered as a replay | ASSUMPTION | From the API doc ("duplicate detection"); the reply is `200` with the original id. |
| Never repeat secret values; no production env files | CONFIRMED | The Turnstile secret and SMTP password are environment variables only. |
| `task-brief`, `contract-lens`, `verify-lens` did not connect in this session | CONFIRMED | Fallback: read the rules by hand, compare DTOs by reading (contract check is manual), run `mvn` directly. |

## 3. Pre-Mortem and Material Risks
- **Weakest link:** the outbox worker. It is the only code that reads rows across tenants, and it rests on an unverified database behaviour (A: role-specific policy inside a definer function). If that does not hold, the design changes before anything else is built; that is why OB-1 is the first test of M4.
- **Likeliest production failures in six months, with prevention:**
  1. **Notification emails silently stop** (Gmail app-password or limit change, SMTP outage, a poison event that fails forever). Prevention: `FAILED` dead-letter state that is queryable, a counter metric and a log line without personal data, the lease so a crashed worker never wedges a row, and a documented daily limit. Residual: nobody is alerted until the dashboard and alerting exist; say this plainly to the owner.
  2. **Cross-tenant leak through the worker or the public path** (event handled under the wrong tenant, key resolved to a tenant but the transaction never bound it). Prevention: the tenant is a parameter of `TenantTaskRunner`, the worker handles each event in its own transaction bound to that event's tenant, public requests run inside `TenantScope` from the key, and tests with two tenants cover the worker, the public endpoint and every new repository.
  3. **Spam or abuse of the public endpoint** (the publishable key is visible in the browser): bounded by scope, origin check, rate limit, honeypot, CAPTCHA, body cap. Residual: the in-process limiter does not share state across instances; `Origin` can be forged by non-browser clients.
  4. (Also watched) **Per-tenant number sequence becomes a hot row** under heavy intake. At the expected volume of a website form this is not a problem; a measured test is in the plan (PI-10), and a block-allocation scheme is the escape.
- **Hidden requirements noted:** duplicate submissions and retries (idempotency), slow or failing SMTP, consent recorded (privacy target in doc 02), visitor-controlled text in an email (header and content injection), PII in logs and error messages, soft delete only, optimistic locking (`version`) on editable rows, an inquiry arriving for a tenant that is suspended (refuse), clock and time zone (store `timestamptz` UTC).
- **Rollback:** every step is separate commits; migrations are forward-only; features are switched by properties that default to off in production (`crm.outbox.enabled`, `crm.public-api.enabled`), so reverting means turning a flag off and then reverting code in a later release. Data created by M3 stays valid if M4 or M5 are switched off.

## 4. Architecture Decision Records
`docs/decisions/ADR-0016-master-data-engine.md`, `ADR-0017-engagement-core.md`, `ADR-0018-outbox-worker-and-public-intake.md` (all Proposed, written with this plan). Amendment to note in `ADR-0015` when M4 lands: `notification` now depends on `outbox::api`.

## 5. Acceptance Criteria
Basis: **C** confirmed from the docs, **A** assumption (owner may change). "Verified by" names planned tests; nothing has run.

### M1 Master data
| ID | Criterion (Given / When / Then) | Basis | Verified by | Result |
|---|---|---|---|---|
| MD-1 | Given a new business is provisioned, when provisioning commits, then it has every system item of the five lists, and a failure in seeding rolls provisioning back | C | `MasterSeedTest.provisioning_seedsAllFiveLists`, `.seedFailure_rollsBack` | Pass (full suite 229 tests, 0 failures, 17-12-2026) |
| MD-2 | Given existing businesses without items, when the application starts, then each gets the missing system items and no edited item is overwritten; running twice changes nothing | C | `MasterSeedTest.backfill_idempotent_keepsEdits` | Pass for the service. The start-up `MasterBackfillRunner` itself has no test (switched off in tests) |
| MD-3 | Given two businesses, when business A reads or writes master items, then it can never see or change B's rows, through the API, the repository and a native query | C | `MasterItemIsolationTest`, `RlsCatalogGuardTest` | Pass (full suite 229/0) |
| MD-4 | Given a table that references a master item, when a row points at an item of another list or another business, then the database refuses it | C | `MasterReferenceIntegrityTest` (also proves the generated-column foreign key assumption) | Pass. The generated-column composite foreign key works on PostgreSQL 16, so the assumption holds |
| MD-5 | Given an item in use, when it is deleted, then 409 `MASTER_ITEM_IN_USE`; when deactivated, then it disappears from the active list and still displays on old records; system items cannot be deleted | C | `MasterDeactivateDeleteTest` | Pass (full suite 229/0) |
| MD-6 | Given a role with Read only on `QUERY_TYPES`, when it adds an item, then 403 `ACCESS_DENIED`; with Write, then 201; every change is audited | C | `MasterAccessTest`, `MasterAuditTest` | Pass (full suite 229/0; `MasterAccessTest` and `MasterGrantsTest` re-run alone after adding 403 checks for reactivate and reorder, 6 tests pass) |
| MD-7 | Given an item with a workflow category, when the label is renamed, then the category and code are unchanged; a system item's code or category cannot be edited; a stale `version` gives 409 | C | `MasterItemUpdateTest` | Pass (full suite 229/0) |
| MD-8 | Given a list read, when many items exist, then the list is one query and returns items in `sort_order` | C | `MasterQueryCountTest` | Pass with a corrected figure: a list read takes 3 statements (tenant binding, list lookup, one item query), not 2, because the tenant `set_config` opens every transaction. The test limit is 3 |

### M2 Engagement core
| ID | Criterion | Basis | Verified by | Result |
|---|---|---|---|---|
| EN-1 | Given a parent id that does not exist in this business (or is deleted, or belongs to another business), when any engagement item is written, then 404 and nothing is stored | C | `EngagementParentResolverTest`, `EngagementParentLookupRegistrationTest` | Pass for notes, assignments, follow-ups and communications (17-12-2026; follow-ups in `FollowUpPathBindingTest`) |
| EN-2 | Given a follow-up id of parent A, when called under parent B's path, then 404 (no cross-parent access) | C | `EngagementPathBindingTest` | Pass for assignments and follow-ups (17-12-2026; `FollowUpPathBindingTest`, `CommunicationLogTest.crossParentIds_areNotFound`) |
| EN-3 | Given a follow-up in the past still `SCHEDULED`, then it is reported overdue without any stored flag; completing it with an outcome records who and when and writes a history event | C | `FollowUpLifecycleTest` | Pass (17-12-2026): overdue is computed, no stored flag; completing needs a valid active outcome and records who, when and the history line |
| EN-4 | Given a follow-up, when rescheduled or cancelled, then status and history change and a second change from a stale `version` gives 409 | C | `FollowUpLifecycleTest.change_fromAStaleVersion_returns409AndChangesNothing` | Pass (17-12-2026). Reschedule is modelled as: old row becomes RESCHEDULED, a new SCHEDULED row points back with `previous_follow_up_id` and copies the contacts; a race on one version gives exactly one 200 and one 409 |
| EN-5 | Given follow-up or log contacts, when a contact of another business or another tenant is passed, then it is refused | C | `EngagementContactReferenceTest` | Pass (17-12-2026). Interpreted as: a contact of another workspace, an unknown id or a deleted contact gives 400 and nothing is stored; the database also refuses it (composite foreign key) |
| EN-6 | Given 120 history events, when the timeline is read with page size 50 and a cursor, then pages are stable, newest first, no event repeated or missed, and the page size is capped | C | `TimelinePagingTest` | Pass (17-12-2026): 120 lines with ties on the instant read as 50, 50, 20 in database order; a line arriving between two reads does not shift page two; size above 100, size 0, a made-up cursor and a lower-case type give 400. `EngagementQueryCountTest`: a timeline page is at most 2 statements (tenant binding and one query), a notes page at most 3 |
| EN-7 | Given `history_event`, when an update or delete is attempted as `app_runtime`, then the database refuses it | C | `HistoryAppendOnlyTest` | Pass (17-12-2026): `permission denied` for UPDATE and DELETE, the line is unchanged |
| EN-8 | Given roles with Read only, Write, and no access on the parent's page, then 403 on write, 200 on read, 403 on read; the queue returns only parents the caller can read | C | `EngagementAccessTest` | Pass for notes, assignments, timeline, follow-ups and communications (17-12-2026); the queue part is in `FollowUpQueueTest.queue_hidesKindsOfRecordTheCallerMayNotRead` (Pass) |
| EN-9 | Given two businesses, then no engagement table, queue or timeline leaks across them | C | `EngagementIsolationTest`, `RlsCatalogGuardTest` | Pass for the three M2a tables (API gives 404, plain SQL as `app_runtime` sees only the bound business, a write for another business is refused by Row-Level Security); M2b adds the four follow-up and communication tables (`FollowUpIsolationAndGrantsTest`: Pass) and the queue (`FollowUpQueueTest.queue_neverShowsAnotherWorkspace`: Pass) |

### M3 Inquiry (internal)
| ID | Criterion | Basis | Verified by | Result |
|---|---|---|---|---|
| IQ-1 | Given a manual create, when saved, then number `INQ-000001`, status NEW, source MANUAL, a history event; the next gets `INQ-000002`; numbers are per business and gap-free under 20 parallel creates | C | `InquiryNumberingTest` | Not run |
| IQ-2 | Given the list, when filtered by status, text, assignee and date range with a sort that is not on the allow-list, then correct rows and 400 for the bad sort; page size capped | C | `InquiryListTest` | Not run |
| IQ-3 | Given statuses by category, when an inquiry is assigned, then NEW becomes ASSIGNED; when worked, IN_PROGRESS; when closed with a reason, CLOSED; a closed inquiry refuses new engagement items and further status changes | C | `InquiryStatusFlowTest` | Not run |
| IQ-4 | Given `GET /inquiries/summary`, then counts per status match the list for the same business | C | `InquirySummaryTest` | Not run |
| IQ-5 | Given a business id on an inquiry, when it belongs to another tenant or is deleted, then refused; linking a visitor's company to an existing business is optional | C | `InquiryBusinessLinkTest` | Not run |
| IQ-6 | Given roles on `INQUIRIES`, then Read and Write rules hold on every endpoint (including the engagement endpoints nested under `/inquiries`) | C | `InquiryAccessTest`, `EndpointAccessGuardTest` | Not run |
| IQ-7 | Given two businesses, then no inquiry, number or summary crosses | C | `InquiryIsolationTest`, `RlsCatalogGuardTest` | Not run |
| IQ-8 | Given the requester's name, email, phone and message, then they are never written to the application log or to an error message | C | `InquiryLoggingTest` | Not run |
| IQ-9 | Given the inquiry's message text, then it is read-only after creation; only business link, query type and status fields change | C | `InquiryUpdateTest` | Not run |

### M4 Outbox and notification email
| ID | Criterion | Basis | Verified by | Result |
|---|---|---|---|---|
| OB-1 | Given the relay claim function, when called as `app_runtime`, then it returns due rows of all tenants; when `app_runtime` runs a plain `SELECT` on `outbox_event` with no tenant set, then zero rows; with tenant A set, only A's | C (assumption under test) | `OutboxRlsRelayPolicyTest` | Not run |
| OB-2 | Given a pending event, when the relay runs, then the handler runs bound to that event's tenant, and a handler that reads another tenant's table sees nothing | C | `OutboxTenantBindingTest` | Not run |
| OB-3 | Given a handler that fails, when retried, then delay doubles up to the cap, attempts rise, and after the maximum the row is `FAILED` with an error text that holds no personal data | C | `OutboxRelayTest.retry_backoff_deadLetter` | Not run |
| OB-4 | Given a worker that dies after claiming, when the lease expires, then another run picks the row up; two relays running together never handle the same row at the same moment | C | `OutboxRelayTest.leaseExpiry`, `.twoRelays_noDoubleHandling` | Not run |
| OB-5 | Given an event handled twice (at least once delivery), then only one notification message row and one email exist for that event id | C | `InquiryNotificationHandlerTest.idempotent` | Not run |
| OB-6 | Given a visitor's subject or name that contains line breaks or header-like text, then the email has none of it as a header; the body is plain text and length capped | C | `InquiryEmailInjectionTest` | Not run |
| OB-7 | Given a rule with more than 5 recipients, or a business over its daily notification cap, then refused / deferred with a clear code | C | `NotificationRuleLimitsTest` | Not run |
| OB-8 | Given SMTP is off or fails, then the inquiry is still saved and visible; `crm.outbox.enabled=false` means events accumulate and nothing is sent | C | `OutboxDisabledTest`, `InquiryNotificationHandlerTest.smtpFailure` | Not run |

### M5 Public intake
| ID | Criterion | Basis | Verified by | Result |
|---|---|---|---|---|
| PI-1 | Given an Admin, when creating an API key, then the full key is returned once and never again; only a hash and prefix are stored; list and revoke work; non-Admins get 403 | C | `ApiKeyManagementTest` | Not run |
| PI-2 | Given a valid key with scope `inquiries:create`, when posting a valid inquiry from an allowed origin, then 201 `{id, number, status}`, one inquiry, one history event and one outbox row, all in one transaction | C | `PublicIntakeEndpointTest.valid` | Not run |
| PI-3 | Given a missing, wrong, expired, revoked or wrong-scope key, then 401 or 403 with the same body for the unknown-key cases; the tenant never comes from the body | C | `ApiKeyAuthTest` | Not run |
| PI-4 | Given an `Origin` not on the key's list, then 403 and no `Access-Control-Allow-Origin`; given a preflight, then only the named headers and the requested origin are allowed | C | `PublicIntakeCorsTest` | Not run |
| PI-5 | Given the same `Idempotency-Key` and body twice, then 200 with the original result and one row; with a different body, then 409 | C | `PublicIntakeIdempotencyTest` | Not run |
| PI-6 | Given more requests than the limit per key or per client address, then 429 with `Retry-After`; other keys are unaffected | C | `PublicIntakeAbuseTest.rateLimit` | Not run |
| PI-7 | Given a filled honeypot, then a `201`-shaped answer and nothing stored (A4); given CAPTCHA configured and a bad or missing token, then refused (A5) | A | `PublicIntakeAbuseTest.honeypot`, `.captcha_failClosed` (with a fake verifier) | Not run |
| PI-8 | Given fields over their limits, unknown `queryType`, or a body over 16 KB, then 400 / 413 with field errors; an unknown `queryType` falls back to `OTHER` per doc 05 | C | `PublicIntakeValidationTest` | Not run |
| PI-9 | Given two businesses with keys, then a key never creates data in the other business and the response never reveals which business it belongs to | C | `PublicIntakeIsolationTest` | Not run |
| PI-10 | Given 50 parallel intake requests for one business, then numbers are unique and gap-free, and the measured p95 and statement count are recorded (target p95 < 500 ms from doc 02, a target, not a result) | C | `PublicIntakeLoadTest` (tagged `perf`) | Not run |
| PI-11 | Given the application starts, then every `/public/v1` endpoint carries `@ApiKeyEndpoint` and an unmarked one stops the start | C | `EndpointAccessGuardTest` extended | Not run |
| PI-12 | Given a suspended business's key, then 403 and nothing is stored | C | `PublicIntakeSuspendedTest` | Not run |

### Cross-cutting (all steps)
| ID | Criterion | Verified by | Result |
|---|---|---|---|
| X-1 | Every new tenant table has Row-Level Security forced and a policy, least-privilege grants (no `DELETE`; `history_event` insert and select only) | `RlsCatalogGuardTest`, `RuntimeRoleIsolationTest` | Not run |
| X-2 | Every new `SECURITY DEFINER` function has a fixed `search_path`, schema-qualified names and `EXECUTE` only to `app_runtime` | `SecurityDefinerGuardTest` | Not run |
| X-3 | Module rules hold: no cycle, allowed dependencies written in `package-info.java` | `ModularityTest` | Not run |
| X-4 | The committed OpenAPI snapshot matches the generated one and the frontend `api:check` passes after regeneration | `OpenApiDocumentTest`, CI drift step (BP-5) | Not run |
| X-5 | Full backend suite green on Docker; secret scan green; no value of a secret, token or visitor field in logs | `mvn test`, `secret-scan.sh`, logging tests | Not run |

## 6. Non-Functional Requirements
- **Targets (from doc 02, not measured):** intake p95 under 500 ms; list and detail p95 under 300 ms; timeline first page under 300 ms.
- **Expected statements per request (design, not measured):** public intake: one function call to resolve the key, then in one transaction about six statements (query-type lookup, replay lookup, number update, inquiry insert, history insert, outbox insert). Inquiry list: one count and one page query. Timeline: one keyset query. Master list: one query. Worker: one claim call per poll, then one transaction per event.
- **Concurrency:** intake is a website form, so a few requests a second is the expected scale; the per-business number update serializes inserts for that business only. Worker batch 20, poll every 5 seconds, lease 5 minutes, maximum 8 attempts, backoff 30 seconds doubling to 1 hour (all configuration). By Little's law, 5 requests a second at 0.2 seconds each is about one request in flight; the database pool is not the limit.
- **Volume:** `history_event` and `message` grow fastest; monthly partitioning is noted in doc 04 and is **not** done now (decision when measurements ask).
- **Retention and privacy:** soft delete only; consent flag and time stored; client address stored only as a salted hash; erase and export per contact are later work (doc 02 privacy target stays open).

## 7. Options Considered and Trade-offs
| Decision | Option | Choice |
|---|---|---|
| Delivery order | A vertical Inquiry slice / B horizontal engines first / C roadmap order | **A** (owner, 17-12-2026) |
| Worker | Poller with lease claim and role-specific policy / bypass-RLS role / JobRunr | **Poller + policy** (ADR-0018); fallback: a narrow worker role |
| Engagement endpoints | Nested under the parent / flat / one generic controller | **Nested** (ADR-0017) |
| Master references | Composite FK with generated type column / service-only checks | **Composite FK**, fallback service-only (ADR-0016) |
| Rate limit | In-process like `LoginAttemptLimiter` / Bucket4j / reverse proxy only | **In-process now**; Redis or the proxy when there are several instances; Bucket4j would need approval |
| CAPTCHA | Interface plus Turnstile, JDK HTTP client / vendor SDK | **Interface plus JDK client** (no dependency) |

## 8. Architecture and Data Flow
Public flow: visitor form, then `POST /public/v1/inquiries` with key, idempotency key and CAPTCHA token. The key hash goes to `resolve_api_key()` (definer function), the answer gives tenant, scopes, origins. The request runs inside `TenantScope(tenant)`. One transaction: master lookup, replay check, number update, `inquiry` insert, `history_event` insert, `outbox_event` insert. Answer `201`. Later the relay claims due events through the definer function, then for each event opens a `TenantScope(event tenant)` transaction, calls the handler (`notification`), which sends the plain-text email and writes a `message` row on the inquiry plus a history event, then marks the event `DONE`.

Modules and allowed dependencies (to be written in each `package-info.java`; `ModularityTest` decides at execution):
- `master` to `iam::api`, `audit::api`, `common`, `platform` (listens to the `BusinessProvisionedEvent` that `iam` publishes; no import of `iam` internals, no cycle).
- `engagement` to `iam::api`, `audit::api`, `master::api`, `contact::api`, `common`, `platform`; defines `EngagementParentLookup`.
- `inquiry` to `engagement::api`, `master::api`, `outbox::api`, `audit::api`, `iam::api`, `common`, `platform`; registers its `EngagementParentLookup` and `MasterUsageCounter`.
- `outbox` to `common`, `platform` only.
- `notification` to `outbox::api`, `common`, `platform` (amends ADR-0015).
- `integration` (public controllers, `@ApiKeyEndpoint`, intake filter chain) to `inquiry::api`, `iam::api`, `common`, `platform`.
- `iam` gains API-key management and `resolve_api_key()` use; it publishes `BusinessProvisionedEvent`.

## 9. Affected Code (planned names; exact names settle when the rule files are read at execution)
| # | Area | New / Modified | Purpose |
|---|---|---|---|
| 1 | `db/migration` `V8` to `V11` (tentative numbers) | New | V8 master data (`master_type`, `master_item`, seeds of the five types); V9 engagement core (history, notes, assignments); V10 engagement follow-ups and communication logs (also adds `uq_contact_id_tenant` on `contact`); the numbers below move up by one: V11 `inquiry`, `inquiry_number_seq`; V12 `outbox_event`, `message`, `notification_rule`, `resolve_api_key()`, claim function, grants |
| 2 | `master/` | New module | entity, repository, service, controller, `MasterSeeder`, `MasterAccessChecker`, `MasterUsageCounter`, DTOs, mapper |
| 3 | `engagement/` | New module | entities, repositories, `EngagementService`, `EngagementParentResolver`, `HistoryRecorder`, `EngagementParentLookup`, queue controller. Per-parent controllers are thin and live in the parent module (inquiry, at M3), not in `engagement/` (decided 17-12-2026, keeps `engagement` free of parent knowledge); M2 tests use a test-only controller and lookup |
| 4 | `inquiry/` | New module | entity, service, controller, numbering, summary, parent lookup and usage counter |
| 5 | `outbox/` | New module | `OutboxPublisher`, `OutboxEventHandler`, `OutboxRelay`, repository, properties |
| 6 | `notification/` | Modified | `InquiryNotificationHandler`, plain-text email builder, `notification_rule` service and controller |
| 7 | `integration/` | New module | public controller, `ApiKeyAuthFilter`, rate limiter, `CaptchaVerifier` and Turnstile implementation, CORS handling |
| 8 | `iam/` | Modified | `ApiKeyService` and controller, `@ApiKeyEndpoint`, `BusinessProvisionedEvent` published from `ProvisioningServiceImpl`, `CallerAccess` exposed as `api`, `SecurityConfig` public chain |
| 9 | `contact/` | Modified | `ContactReferenceService` (`api`) |
| 10 | `common/` | Modified | new `ErrorCode` values, shared page and cursor DTO helpers if missing |
| 11 | `audit/` | Modified | new `AuditAction` and `AuditEntityType` values |
| 12 | `ModularityTest` expectations, `package-info.java` files, `EndpointAccessGuard` | Modified | new modules and marker |
| 13 | `frontend/openapi/openapi.json` | Modified (refresh) | after each step that changes the contract; the frontend is not edited here |
| 14 | `docs/` | Modified | doc 05 (nested engagement paths, new endpoints), doc 09 (seeded five lists, mapping), module pages, `AGENTS.md` status, ADR-0015 note |

## 10. API Contracts and Database Design
Planned endpoints (all `/api/v1`, problem+json errors, page size capped, sort on an allow-list, DTOs only):
- **Master:** `GET /master-types`, `GET /masters/{typeCode}/items?active=`, `GET /masters/bundle?types=`, `POST /masters/{typeCode}/items`, `PATCH /masters/{typeCode}/items/{id}`, `POST .../{id}/deactivate`, `POST .../{id}/reactivate`, `POST /masters/{typeCode}/reorder`, `DELETE .../{id}` (soft). Errors: `MASTER_TYPE_NOT_FOUND`, `MASTER_ITEM_IN_USE`, `MASTER_ITEM_SYSTEM_LOCKED`, `MASTER_ITEM_VERSION_CONFLICT`, `MASTER_ITEM_CODE_TAKEN`.
- **Inquiry:** `GET/POST /inquiries`, `GET/PATCH /inquiries/{id}`, `POST /inquiries/{id}/assign`, `POST /inquiries/{id}/status`, `POST /inquiries/{id}/close`, `GET /inquiries/summary`. (`/convert` waits for Lead.)
- **Engagement under `/inquiries/{id}`:** `follow-ups` (list, create), `follow-ups/{fid}` (patch), `.../complete`, `.../reschedule`, `.../cancel`; `communications` (list, create, patch, delete); `notes` (list, create); `assignments` (list, create, delete); `timeline?types=&cursor=&size=`. Cross-parent: `GET /follow-ups?bucket=&assigneeId=`.
- **Notification rules:** `GET/POST/PATCH /notification-rules` (page `NOTIFICATION_RULES`).
- **API keys:** `GET/POST /api-keys`, `POST /api-keys/{id}/revoke` (page `API_KEYS`, Admin only).
- **Public:** `POST /public/v1/inquiries` as in doc 05 section 4, plus optional field `hp` (honeypot). Responses `201`, replay `200`, `400/422`, `401/403`, `409`, `413`, `429`.
- **Tables:** all tenant tables carry `tenant_id`, audit columns, `status smallint`, `version`, soft-delete columns, Row-Level Security forced, composite foreign keys inside the module (like `contact` to `business`). Indexes lead with `tenant_id`: `(tenant_id, status_id, created_at desc)` and `(tenant_id, lower(requester_email))` on `inquiry`; `(tenant_id, parent_type, parent_id, occurred_at desc, id)` on `history_event` and each engagement table; `(tenant_id, assignee, scheduled_at)` for the queue; `outbox_event (status, next_attempt_at)` for claiming. Unique `(tenant_id, idempotency_key)` on `inquiry`. Grants: `SELECT, INSERT, UPDATE` on mutable tables, `SELECT, INSERT` on `history_event`, no `DELETE`.
- **Inquiry columns (doc 04, plus):** `number`, `source`, requester name / email / phone, `company_name`, `business_id` (composite foreign key), `query_type_id`, `status_id` (both composite foreign keys with generated type code), `subject`, `message`, `consent`, `consent_at`, `source_meta jsonb`, `client_hash`, `idempotency_key`, `request_hash`, `closed_reason`.

## 11. Performance and Regression Matrix
| Changed item | Dependent | Potential failure | Risk | Regression test | Result |
|---|---|---|---|---|---|
| `ProvisioningServiceImpl` publishes an event | Provisioning command, `ProvisioningServiceTest`, buyer onboarding | Seeding failure blocks or half-provisions a business | High | `ProvisioningServiceTest`, `MasterSeedTest.seedFailure_rollsBack`, `ProvisioningCommandTest` | Not run |
| `SecurityConfig` gets a second chain for `/public/v1/**` | Every existing endpoint | Public chain order breaks session endpoints or opens a path | High | `AuthFlowTest`, `AccessEnforcementTest`, `EndpointAccessGuardTest`, `PublicIntakeCorsTest` | Not run |
| `@ApiKeyEndpoint` added to the start-up guard | Start-up of the whole app | Guard rejects or accepts wrongly | Medium | `EndpointAccessGuardTest` extended | Not run |
| New definer functions and `outbox_event` policy | Row-Level Security of all tables | A function runs with wrong search path or grants | High | `SecurityDefinerGuardTest`, `RlsCatalogGuardTest`, `RuntimeRoleIsolationTest`, `OutboxRlsRelayPolicyTest` | Not run |
| `CallerAccess` and `ContactReferenceService` exposed as `api` | `iam`, `contact` | Module rules or behaviour change | Low | `ModularityTest`, `ContactEndpointsTest`, `CallerAccessCacheTest` | Not run |
| New migrations | All tenant tables, Testcontainers start-up time | Slower suite, version collision with carry-over `V8` | Medium | full `mvn test`; version check at execution | Not run |
| OpenAPI document grows | Frontend generated types, `api:check`, BP-5 CI gate | Gate fails until the snapshot is refreshed | Low | `OpenApiDocumentTest`, `npm run api:check` | Not run |
| Scheduling turned on | Test contexts | Relay runs during unrelated tests | Medium | relay off by default; `OutboxDisabledTest` | Not run |
| `notification` imports `outbox::api` | ADR-0015 rule | Rule text out of date | Low | `ModularityTest`, ADR-0015 note | Not run |

## 12. Rollout and Rollback
- **Order:** M1, then M2, M3, M4, M5; each step ends with its tests, a security-review pass of what it added, the OpenAPI snapshot refresh, and the owner's approval of the exact git commands. M4 starts with OB-1 only; if it fails, stop and revise ADR-0018.
- **Deployment:** migrations run by the pipeline with `app_migrator`, not the application. Production flags `crm.outbox.enabled=false` and `crm.public-api.enabled=false` on first deploy; turn the worker on with real SMTP settings in the git-ignored environment and watch one real notification; then turn the public API on with one key and the real origin. Nothing on `upcraft.tech` changes until the owner approves that work.
- **Rollback:** turn the flags off; revert application commits in a later release; migrations stay (forward-only, additive). Created inquiries and history remain valid.
- **Owner-held:** real SMTP check, Turnstile secret and site key, naming the `Upcraft-tech` host (origin list), the first public key, and the frontend smoke run.

## 13. Implementation Checklist
- [ ] 0. Read the rule files in `CLAUDE.md` for Java, entities and SQL, and `testing.md`; `git status`; run the baseline `mvn test` and record the count (last known 199 tests, 0 failures on 17-12-2026, not re-run for this plan)
- [x] 0a. Confirm migration numbers against the carry-over plan (BP-9, BP-12) before writing any file. Done 17-12-2026: nothing from the carry-over plan is written yet, so `V8` is used by M1 (`V8__master_data.sql`); BP-9 or BP-12 take the next free number when they are done.
- [x] M1.1 Migration, entities, seeder, event from provisioning, backfill, controller, tests MD-1 to MD-8, audit values, `MasterUsageCounter`. Done 17-12-2026: full `mvn test` with Docker, 229 tests, 0 failures (199 earlier + 30 new). The generated-column foreign key (MD-4) works on PostgreSQL 16. MD-8 counts 3 statements per list read (tenant binding, list lookup, one item query), not 2 as first written. Tests are in `backend/src/test/java/com/upcraft/crm/master/`. Start-up backfill is switched off in tests (`crm.master.backfill-on-startup=false` in `AbstractTenancyIntegrationTest`), so the runner itself has no test; the service it calls does (MD-2).
- [~] M1.2 Security review of M1, OpenAPI snapshot refresh, owner approves commits. Security review done 17-12-2026 (no High or Medium findings; two Low and three Info, see the chat report); added 403 checks for reactivate and reorder in `MasterAccessTest` and `MasterGrantsTest` (runtime role cannot change `master_type`, cannot delete items). Snapshot refreshed 17-12-2026 with the owner's approval (`frontend/openapi/openapi.json`, 436 lines added, none removed; `npm run api:gen` regenerated `schema.generated.ts`; `npm run typecheck` passes). Open: commits need the owner's approval.
- [x] M2a Migration `V9` (`history_event`, `note`, `assignment`), parent resolver and lookup, history recorder, notes, assignments, timeline paging, `MemberReferenceService` (new `iam::api`, for the assignee check); tests EN-1, 2, 6, 7, 9 and the EN-8 part the engine owns. Done 17-12-2026: 32 new tests in `backend/src/test/java/com/upcraft/crm/engagement/`, all pass; full suite (M2a code only, before the M2b migration): 262 tests, 0 failures, 0 skipped, including `ModularityTest`, `RlsCatalogGuardTest` and `OpenApiDocumentTest` (snapshot unchanged). Two deviations from the plan text: (1) the thin controllers per parent type are written by the parent module (inquiry, at M3), not in `engagement`, so M2 ships no dead endpoints and the OpenAPI snapshot is unchanged; the tests use a test-only controller and lookup in `src/test`. (2) Follow-up and communication tables go in the next free migration number (M2b), not in `V9`.
- [x] M2b Follow-ups (create, complete, reschedule, cancel), communication logs, "my follow-ups" queue, `ContactReferenceService` (`contact::api`), `MasterUsageCounter` beans for follow-up mode and communication type and outcome, next migration; tests EN-3, EN-4, EN-5 and the queue part of EN-8. Full backend suite 17-12-2026: 303 tests, 0 failures, 0 errors, 0 skipped (includes `ModularityTest`, `RlsCatalogGuardTest`, `OpenApiDocumentTest`)
- [x] M2.2 Doc 05 update (nested paths), review, snapshot, commits. Done 17-12-2026: doc 05 updated; `upcraft-code-review` and `upcraft-security-review` run (lens tools were not connected, so build, contract and entity checks were done by `mvn` and by reading); fixed: partial indexes now `WHERE status <> 9` (V9, V10; V7 and V8 still use `deleted_at IS NULL` and need a migration if deployed), queue time zone checked at start-up, reference records made top-level, `FollowUpServiceImpl` under 300 lines, notes paging stable, `bucket` no longer logged. Full suite 306 tests, 0 failures. Backend committed locally as `fda117c` (not pushed). **Open:** contact names in follow-up and communication responses reach roles without Contacts read (owner decision: accept and record in ADR-0017, or hide); each M3 parent controller needs a test that a role without the page gets 403 on every engagement endpoint; the OpenAPI snapshot is refreshed but not committed (commit it with the frontend types once reviewed)
- [ ] M3.1 Migration, inquiry service and controller, numbering, summary, parent lookup, usage counter; tests IQ-1 to IQ-9
- [ ] M3.2 Review, snapshot, commits
- [ ] M4.0 `OutboxRlsRelayPolicyTest` (OB-1) first; stop and revise ADR-0018 if it fails
- [ ] M4.1 Outbox, relay, message, notification rule, handler, email builder; tests OB-2 to OB-8
- [ ] M4.2 Review, ADR-0015 note, commits; owner turns the worker on with real SMTP
- [ ] M5.1 API key service and controller, `resolve_api_key()`, intake filter chain, rate limiter, CAPTCHA interface and Turnstile, public controller; tests PI-1 to PI-12
- [ ] M5.2 Full security review of the public path (`upcraft-security-review`), snapshot, commits
- [ ] 99. Definition-of-done report: `mvn test` result, what was not run (real SMTP, Turnstile, load numbers, browser), remaining risks; handoff; then plan the frontend prompt and the Lead module

## 14. Not Verified by This Plan
Nothing in this plan has been run. In particular: both database assumptions (generated-column foreign keys; role-specific policy inside a definer function), Spring Boot 4 behaviour of the second security filter chain, every performance number, real SMTP and Gmail limits, Turnstile behaviour, and the exact existing signatures of `CallerAccess`, `AccessGuard`, `TenantScope` and the provisioning service beyond what I read. The effort is my estimate, not a measurement: roughly 5 to 7 weeks for one experienced developer for all five steps, with M2 and M5 the largest. I did not read the IAM and Business service code in full, so the list of touched classes can grow.
