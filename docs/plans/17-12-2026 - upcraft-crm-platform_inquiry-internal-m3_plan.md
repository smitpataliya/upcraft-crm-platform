# upcraft-crm-platform - Inquiry (internal, M3) Plan

## Task Level: T2 (new tenant table, new module, new endpoints and access rules; no public endpoint, no background job). It sits inside the approved T3 slice, so ADR-0016 and ADR-0017 already cover its main decisions and no new ADR is needed. Two small decisions are recorded here (section 7).
## Status: In progress. 17-12-2026: the owner told Claude to implement M3 ("please implement the thing you have to implement") without answering the five questions in section 2, so the **default answer to each question is used**. Any answer can still be changed before the commits.

Parent plan: `17-12-2026 - upcraft-crm-platform_inquiry-vertical-slice_plan.md` (approved 17-12-2026; M1 and M2 done and committed). This plan details step M3 and refines its checklist items M3.1 and M3.2. Where the two differ, the differences are listed in section 2 and need the owner's yes.

Sources read for this plan: the parent plan, ADR-0017, docs 04, 05, 09 and 02 (inquiry rows), migrations `V7`, `V8`, `V9`, `V10`, `PageCode`, `EngagementParentLookup`, `EngagementParentReference`, `HistoryRecorder`, `AssignmentService`, `FollowUpService`, `MasterUsageCounter`, `MasterItemReferenceService`, `BusinessReferenceService`, `BusinessController`, the engagement test support classes. Not read yet: the Java rule files (read at execution, once per chat), `BusinessServiceImpl` and the entities line by line, `AssignmentServiceImpl` transaction settings, the contact and note services.

## 1. Confirmed Understanding
- **Business goal and user outcome:** a staff member can see all inquiries of their business with status counts, create one by hand, open it, link it to a business, assign it to a colleague, change its status, work it with the engagement panel (notes, follow-ups, communications, history) and close it with a reason. This gives the engagement engine its first real parent and gives M4 and M5 (email, public form) something to create.
- **In scope:** migration `V11` (`inquiry`, `inquiry_number_seq`), the `inquiry` module (entity, repository, service, two controllers, mapper, DTOs), per-business numbering `INQ-000001`, list with filters and sort allow-list, `GET /inquiries/summary`, `EngagementParentLookup` for `INQUIRY`, `MasterUsageCounter` for `INQUIRY_STATUS` and `INQUIRY_QUERY_TYPE`, thin engagement controller nested under `/inquiries/{id}`, audit entries, history lines, OpenAPI snapshot refresh, doc updates.
- **Out of scope:** convert to lead (needs Lead; `converted_lead_id` is added then), the public endpoint and its columns (M5), outbox and email (M4), attachments, the frontend (its own prompt after the snapshot is committed), import, delete of an inquiry, reopen of a closed inquiry.
- **Confirmed from the code and docs:**
  - Statuses are the master list `INQUIRY_STATUS`, seeded by `V8` with system items `NEW` (category OPEN), `ASSIGNED` and `IN_PROGRESS` (ACTIVE), `CONVERTED` (CONVERTED), `CLOSED` (CLOSED). Code logic must use codes of system items and categories, never labels. Both inquiry lists are already guarded by the `QUERY_TYPES` page in `V8`, so assumption A1 of the parent plan is settled: no new page code.
  - `INQUIRIES` already exists in `PageCode`; the lookup guards `INQUIRY` with it.
  - `assignment` has **no role column** (no RESPONSIBLE or COLLABORATOR; doc 04 said there would be). A person is assigned once per parent, and several people can be assigned at once.
  - `history_event.event_type` is a free upper-case code (`^[A-Z][A-Z0-9_]*$`) and `HistoryRecorder.record` takes a string, so the inquiry module can write its own event types (`INQUIRY_CREATED`, `INQUIRY_STATUS_CHANGED`, ...) without changing the engagement module. The timeline type filter accepts any code of that shape.
  - `EngagementParentReference.open` is how a parent says "closed": the engine then refuses new notes, assignments, follow-ups and communications.
  - `uq_business_id_tenant` and `uq_master_item_id_tenant_type` exist, so composite foreign keys work the same way as in `V10`.
  - Latest migration is `V10`, so `V11` is free.

## 2. Assumptions, Constraints and Owner Questions
| Item | Class | Detail |
|---|---|---|
| Workspace rules for Java, entities, SQL, API and tests are read before the first edit | CONFIRMED (`CLAUDE.md`) | At execution. |
| No new dependency | CONFIRMED | None needed. |
| Schema only by forward-only Flyway file; the agent never runs it on a real database | CONFIRMED | Tests run it on Testcontainers. |
| Migration `V11` may collide with a carry-over item (BP-9, BP-12) | CONFIRMED risk | Re-check the next free number before writing the file. |
| `task-brief`, `contract-lens`, `verify-lens` were not connected earlier today | CONFIRMED | Fallback: read the rules by hand, check DTOs against the frontend types by reading, run `mvn` directly. Say so in the report. |
| `AssignmentServiceImpl.assign` joins the caller's transaction (so assign plus status change plus history are one unit) | ASSUMPTION | Not read yet. Execution checks it first; if it opens its own transaction, the plan needs a change before code. |
| The business list's search style (`Specification`, contains match) is the pattern to copy | ASSUMPTION | `BusinessRepository` was not read line by line. |
| A closed inquiry is final: no reopen, no status change, no new engagement items | ASSUMPTION | From the parent plan's IQ-3. A reopen needs its own rule and test. |
| `CONVERTED` is never set in this slice (only Lead sets it) | ASSUMPTION | The status endpoint refuses it. |

**Questions for the owner (defaults in bold; at most five):**
1. **Assignee filter.** The list must filter by "assigned to me" and still page in SQL. Options are in section 7. **Default: the inquiry repository reads the `assignment` table with a read-only `EXISTS` condition (no copy of the assignee on the inquiry row).**
2. **Which statuses can a person pick by hand?** **Default: only items of category ACTIVE (so the tenant's own "Waiting for customer" status works); `NEW` is set at create, `ASSIGNED` by assigning, `CLOSED` by the close action, `CONVERTED` by Lead later.** Assigning moves only a `NEW` (category OPEN) inquiry to `ASSIGNED`; it never moves one that is already in progress or closed backwards.
3. **Assign endpoint.** The parent plan lists both `POST /inquiries/{id}/assign` and `POST .../assignments`. **Default: keep only `assign` (adds the person and moves NEW to ASSIGNED in one transaction), plus `GET .../assignments` and `DELETE .../assignments/{id}`; no plain `POST .../assignments`, so the status rule cannot be bypassed.** Removing the last person does not change the status.
4. **Columns now or later.** The parent plan's inquiry column list includes public-intake fields. **Default: `V11` holds only what M3 uses; `consent`, `consent_at`, `source_meta`, `client_hash`, `idempotency_key`, `request_hash` come in the M5 migration (additive, nullable).** This avoids unused columns and an unused unique index.
5. **Closing reason.** **Default: required free text, 1 to 500 characters, shown on the record and in the history line** (not a master list; the five seeded lists have no close-reason list).

## 3. Pre-Mortem and Material Risks
- **Weakest link:** the engagement endpoints are many (notes, assignments, follow-ups with four actions, communications with four actions, timeline), so one forgotten `@RequiresAccess` or a wrong page on one of them is the most likely defect. The start-up guard `EndpointAccessGuardTest` catches a missing annotation but not a wrong level or page. Prevention: one access test that walks every `/inquiries/{id}/...` route with three roles (no access, Read only, Write) and checks 403 / read-only / success (IQ-10).
- **Likeliest failures in six months:**
  1. **Cross-tenant read through the new native `assignment` condition or through `inquiry` queries.** Prevention: Row-Level Security on `inquiry` and `inquiry_number_seq`, `tenant_id` first in every index, and two-tenant tests for the list, the summary, the assignee filter and the number sequence.
  2. **Slow list or search at large volume** (doc 02 targets p95 under 300 ms at 1 M rows per business). A contains search on name and subject cannot use a normal index. Prevention: filters by status, assignee and date use indexes; the text search is measured on a seeded large table before M3 is called done; a trigram index (`pg_trgm`, needs a database extension decision) is the escape, not built now. **Measured 17-12-2026 at 100,000 rows (see section 14): the target is met for the list, the filters and the summary and missed by the text search. Decision on the search needed from the owner.**
  3. **Number sequence contention or gaps** under parallel creates. Prevention: one row-locked upsert per business in the same transaction as the insert, a 20-parallel test (IQ-1); a rollback gives the number back, so numbers stay gap-free.
- **Hidden requirements noted:** optimistic locking on edits (`version`), soft delete columns (kept for consistency; no delete endpoint), a business that is deactivated after linking (old link stays, new link refused), the requester's email and phone never in logs or errors (IQ-8), page-size cap and sort allow-list, `Cache-Control: no-store` on responses like the Business controller, time stored in UTC.
- **Rollback:** M3 adds a table and endpoints only. Reverting the commit and leaving `V11` in place is safe (forward-only, the table is unused). No flag is needed because nothing else calls it yet.

## 4. Architecture Decision Record
No new ADR. Covered by ADR-0016 (master items, composite foreign keys) and ADR-0017 (parent lookup, nested controllers, history in the same transaction, decision 9 on contact names). The assignee-filter decision is recorded in section 7; if the owner picks the default, add one line to ADR-0017's Consequences at the end of M3.

## 5. Acceptance Criteria
Basis: **C** confirmed from docs or code, **A** assumption. Nothing has run. IQ-1 to IQ-9 come from the parent plan; IQ-10 to IQ-13 are added here.

| ID | Criterion (Given / When / Then) | Basis | Verified by | Result |
|---|---|---|---|---|
| IQ-1 | Given a manual create, then number `INQ-000001`, status NEW (the system item with code `NEW`), source MANUAL, one history line `INQUIRY_CREATED`, one audit entry; the next is `INQ-000002`; numbers are per business and gap-free under 20 parallel creates; a failed create (for example an invalid query type) leaves no gap | C | `InquiryNumberingTest` | Not run |
| IQ-2 | Given the list, when filtered by status, text, assignee and date range, then only matching rows of this business come back; a sort field not on the allow-list gives 400 `VALIDATION_ERROR`; page size is capped at 100 | C | `InquiryListTest` | Not run |
| IQ-3 | Given statuses by category: assign moves NEW to ASSIGNED, a manual change moves to an ACTIVE item, close moves to CLOSED with a reason; a closed inquiry refuses status change (409), close again (409) and every new note, assignment, follow-up and communication (409); `CONVERTED` cannot be chosen | C / A | `InquiryStatusFlowTest` | Not run |
| IQ-4 | Given `GET /inquiries/summary`, then the count per status item and per category equals the list's count for the same business and filter-free view | C | `InquirySummaryTest` | Not run |
| IQ-5 | Given a `businessId`, when it belongs to another business, is unknown, is deleted or inactive, then 400 and nothing stored; linking later through PATCH works and writes a history line; the business name shows on the inquiry | C | `InquiryBusinessLinkTest` | Not run |
| IQ-6 | Given roles on `INQUIRIES`: Read allows list, detail, summary and every engagement read; Write is needed for create, change, status, assign, close and every engagement write | C | `InquiryAccessTest`, `EndpointAccessGuardTest` | Not run |
| IQ-7 | Given two businesses, then no inquiry, number, summary count or assignee filter result crosses; plain SQL as `app_runtime` sees only the bound business | C | `InquiryIsolationTest`, `RlsCatalogGuardTest` | Not run |
| IQ-8 | Given requester name, email, phone and message, then they are not written to the application log or to an error message | C | `InquiryLoggingTest` | Not run |
| IQ-9 | Given an inquiry, then the requester fields and message are read-only after create; PATCH changes only the business link, the query type and the company name; a stale `version` gives 409 | C | `InquiryUpdateTest` | Not run |
| IQ-10 | Given a role without Read on `INQUIRIES` (and one with Read only), when it calls every engagement endpoint under `/inquiries/{id}` (notes, assignments, follow-ups and each action, communications and each action, timeline), then 403 for no access on reads and writes, and 403 for Read only on writes, 2xx on Read-only reads. This closes the open item from M2.2 | C | `InquiryEngagementAccessTest` | Not run |
| IQ-11 | Given an inquiry id of another business or an unknown id on any `/inquiries/{id}/...` route, then 404 and nothing stored | C | `InquiryEngagementIsolationTest` | Not run |
| IQ-12 | Given the assign action, when the assignment, the status change or the history line fails, then none of the three is stored (one transaction); assigning a person twice gives the engine's existing answer | C | `InquiryAssignTransactionTest` | Not run |
| IQ-13 | Given a status or query type item that an inquiry uses, when the master engine is asked to delete it, then 409 `MASTER_ITEM_IN_USE`; deactivated, it still shows on old inquiries and is refused for new ones | C | `InquiryMasterUsageTest` | Not run |

## 6. Non-Functional Requirements
- **Targets (doc 02, not measured):** list and detail p95 under 300 ms at 1 M inquiries per business; timeline first page under 300 ms (already measured only for statement count in M2).
- **Statements per request (design, not measured):** detail about 4 (tenant binding, inquiry, master items in one query, business name); list about 5 (tenant binding, count, page, master items batch, business names batch); summary 2 (tenant binding, one grouped count); create about 6 (tenant binding, status and query type lookup, number upsert, insert, history insert, audit). Tests assert upper limits like `MasterQueryCountTest` did (`InquiryQueryCountTest`, added to IQ-2 and IQ-4).
- **Concurrency:** staff use, a few requests a second. The number upsert serializes creates of one business only (Little's law at 5 per second and 50 ms is far below one in flight).
- **Volume:** `inquiry` is the table that grows fastest after `history_event`; no partitioning now (doc 04 says decide when measurements ask).
- **Retention:** soft delete columns present, no delete endpoint; erase and export per contact stay open (doc 02).

## 7. Options Considered and Trade-offs
**Decision 1: how the list filters by assignee** (assignment rows live in the engagement module, there is no role column, several people can be assigned).

| Option | How | Speed | Cost and risk | Decision |
|---|---|---|---|---|
| A | Copy the assignees onto the inquiry (`assignee_user_ids uuid[]`) and keep it in step | Fastest filter | Two sources of truth; drift if any code path forgets to update; array index; more tests | Rejected |
| B (default) | `inquiry` repository adds a read-only `EXISTS` on `assignment` (same `tenant_id`, `parent_type = 'INQUIRY'`, `parent_id`, live row) | One indexed sub-lookup per row using `idx_assignment_assignee` | The inquiry module reads one table of the engagement module (a shared, documented polymorphic design, doc 04); a schema change to `assignment` needs this query updated; guarded by `InquiryListTest` | Selected, if owner agrees |
| C | `engagement` exposes "parent ids assigned to user" and the list uses `id IN (...)` | Breaks with many assigned parents (long id lists, paging gets wrong) | Rejected |

Evidence that would change the choice: the measured list time at volume is poor with B, or Lead and Deal need the same filter (then move the query behind an `engagement::api` method that returns a SQL condition, not ids).

**Decision 2: where the engagement endpoints live.** Nested under `/inquiries/{id}` in the `inquiry` module (ADR-0017 option 2), split in two controllers so each stays small: `InquiryController` (create, list, detail, change, status, assign, close, summary) and `InquiryEngagementController` (notes, assignments list and delete, follow-ups, communications, timeline). All delegate to the engagement services. No alternative worth comparing.

**Decision 3: text search.** Contains match on requester name, subject and company, prefix match on number and email, same style as the Business list; a trigram index is only added if the large-table measurement fails (section 3).

## 8. Architecture and Data Flow
- Create: controller (`INQUIRIES` Write) -> `InquiryService.createInquiry` in one transaction: find active query type (`MasterItemReferenceService`), find system status item `NEW`, optional `BusinessReferenceService.requireActiveBusiness`, number upsert, insert, `HistoryRecorder.record(INQUIRY, id, INQUIRY_CREATED, ...)`, audit entry. Answer 201 with the inquiry DTO.
- Assign: `InquiryService.assign` -> check open -> `AssignmentService.assign` (member check, history `ASSIGNEE_ADDED` by the engine) -> if status category is OPEN set `ASSIGNED` and record `INQUIRY_STATUS_CHANGED` -> all in one transaction.
- Engagement: the lookup bean `InquiryParentLookup` answers `parentType() = "INQUIRY"`, `pageCode() = INQUIRIES`, `findParent` through the repository (tenant-bound transaction), `open = status category is not CLOSED or CONVERTED`. `EngagementParentLookupRegistrationTest` already refuses two lookups for one type; the test-only `TestParentLookup` uses another type, so both coexist.
- Module rule (to write in `package-info.java`; `ModularityTest` decides): `inquiry` may use `engagement::api`, `master::api`, `business::api`, `iam::api`, `audit::api`, `common`, `platform`. No module depends on `inquiry` yet.

## 9. Affected Code (planned names; exact names settle after the rule files are read)
| # | Area | New / Modified | Purpose |
|---|---|---|---|
| 1 | `db/migration/V11__inquiry.sql` | New | `inquiry` (composite foreign keys to business, status item, query type item; unique `(tenant_id, number)`; indexes led by `tenant_id`), `inquiry_number_seq`, Row-Level Security forced, grants (`SELECT, INSERT, UPDATE`; no `DELETE`) |
| 2 | `inquiry/` entity, repository, service and impl, controllers, DTOs, mapper, config properties (limits), `package-info.java` | New | the module |
| 3 | `inquiry/service/impl/` `InquiryParentLookup`, `InquiryStatusUsageCounter`, `InquiryQueryTypeUsageCounter` | New | plug into engagement and master |
| 4 | `audit/enums` `AuditEntityType`, `AuditAction` | Modified | add `INQUIRY` and the actions used |
| 5 | `common` `ErrorCode` | Modified | `INQUIRY_CLOSED`, `INQUIRY_STATUS_NOT_ALLOWED`, `INQUIRY_NOT_FOUND` (if the existing codes do not fit; check first) |
| 6 | `ModularityTest`, `EndpointAccessGuardTest` expectations | Modified if needed | new module |
| 7 | `frontend/openapi/openapi.json` | Modified (refresh) | owner approval needed for the snapshot as before; frontend not edited |
| 8 | `docs/05`, `docs/04`, module page `docs/modules/inquiry.md`, project `AGENTS.md` status, parent plan checklist, ADR-0017 line | Modified / New | docs |

## 10. API Contracts and Database Design
All under `/api/v1`, problem+json errors, DTOs only, no entity returned, page size capped at 100, sort on an allow-list (`createdAt`, `number`, `status`, `requesterName`).
- `GET /inquiries?status=&category=&q=&assigneeId=&from=&to=&page=&size=&sortBy=&sortDirection=` (INQUIRIES Read)
- `GET /inquiries/summary` (Read), `GET /inquiries/{id}` (Read)
- `POST /inquiries` (Write): `requesterName`, `requesterEmail`, optional `requesterPhone`, `companyName`, `businessId`, `queryTypeItemId`, `subject`, `message`
- `PATCH /inquiries/{id}` (Write, `version` required): `businessId`, `queryTypeItemId`, `companyName`; requester fields, subject and message are not editable (IQ-9)
- `POST /inquiries/{id}/status` (`statusItemId`, `version`), `POST /inquiries/{id}/assign` (`userId`), `POST /inquiries/{id}/close` (`reason`, `version`) (Write)
- Engagement under `/inquiries/{id}`: `notes` (GET, POST), `assignments` (GET, DELETE `/{assignmentId}`), `follow-ups` (GET, POST, PATCH `/{fid}`, POST `/{fid}/complete|reschedule|cancel`), `communications` (GET, POST, PATCH, DELETE), `timeline?types=&cursor=&size=`; Read for GET, Write for the rest.
- **Table `inquiry`:** `id`, `tenant_id`, `number varchar(20)`, `source` (check: `MANUAL`, `WEBSITE_API`, `IMPORT`), `requester_name`, `requester_email`, `requester_phone`, `company_name`, `business_id` (composite FK to `business`), `query_type_item_id` plus generated type code `INQUIRY_QUERY_TYPE` (composite FK to `master_item`), `status_item_id` plus generated type code `INQUIRY_STATUS`, `subject`, `message`, `closed_at`, `closed_by_user_id`, `closed_reason`, the usual audit, soft-delete and `version` columns. Check: a closed inquiry has `closed_at`, `closed_by_user_id` and `closed_reason`; no other has. Indexes: `(tenant_id, status_item_id, created_at DESC, id DESC)`, `(tenant_id, created_at DESC, id DESC)`, `(tenant_id, lower(requester_email))`, `(tenant_id, business_id)` where not null, `(tenant_id, query_type_item_id)` for the usage counter, all with the same `WHERE status <> 9` rule as `V10`. Unique `(tenant_id, number)`.
- **Table `inquiry_number_seq`:** `tenant_id` primary key, `next_value bigint`. Row-Level Security, `SELECT, INSERT, UPDATE` only.
- Number format: `INQ-` plus six digits; past 999999 it widens (no overflow).

## 11. Performance and Regression Matrix
| Changed item | Dependent | Potential failure | Risk | Regression test | Result |
|---|---|---|---|---|---|
| New `inquiry` module and lookup | `EngagementParentLookup` registry, `ModularityTest` | Two lookups with one type, forbidden dependency | Medium | `EngagementParentLookupRegistrationTest`, `ModularityTest` | Not run |
| Two new `MasterUsageCounter` beans | Master delete rules | A used status item can be deleted | Medium | `MasterDeactivateDeleteTest`, `InquiryMasterUsageTest` | Not run |
| New tables | Row-Level Security catalog, runtime grants | Missing policy or a `DELETE` grant | High | `RlsCatalogGuardTest`, `RuntimeRoleIsolationTest` | Not run |
| New endpoints | start-up access guard, OpenAPI snapshot | Unannotated endpoint, snapshot drift | Medium | `EndpointAccessGuardTest`, `OpenApiDocumentTest`, `npm run api:check` | Not run |
| `AuditEntityType` and `AuditAction` grow | audit log reads | Enum mapping of old rows | Low | existing audit tests | Not run |
| Full suite on Docker | all modules | Slower Testcontainers start | Low | full `mvn test` (last known 306 tests, 0 failures on 17-12-2026, not re-run for this plan) | Not run |

## 12. Rollout and Rollback
- Order: the parent plan's M3 step. One commit for migration, entity and service; one for controllers and tests; one for docs and snapshot (the owner approves each exact git command).
- No flags. The endpoints are reachable once deployed; the Inquiries menu entry stays hidden because the frontend is not built (the page code exists, role access to it is the owner's choice).
- Rollback: revert the application commits; leave `V11` (forward-only, table unused). No data of other modules depends on it.
- Owner-held: the frontend smoke run and the OpenAPI snapshot approval.

## 13. Implementation Checklist
- [ ] 0. Read the Java, entity, SQL, API, testing, security and performance rule files from `CLAUDE.md`; `git status`; run the baseline `mvn test` and record the count; confirm `V11` is free; read `AssignmentServiceImpl` transaction behaviour and `BusinessRepository` search style (two assumptions in section 2)
- [ ] M3.1 `V11`, entity, repository, number allocation, DTOs, mapper, `InquiryService` (create, list, detail, change, summary, status, assign, close), lookup and usage counters; tests IQ-1 to IQ-5, IQ-7 to IQ-9, IQ-12, IQ-13, `InquiryQueryCountTest`. **Done 17-12-2026 (the migration is `V12`; `V11` was taken). The 13 `Inquiry*Test` classes pass (56 tests); the full suite passed (368 tests) before `InquiryQueryCountTest` (2 tests, pass) and the measurement test were added. `InquiryQueryCountTest` proves a page of 5 and a page of 50 take the same number of statements (no query per row); its upper limits (7 for a list page, 5 for the summary) are my estimates, not the observed counts, so they are loose.**
- [x] M3.2 `InquiryController` and `InquiryEngagementController`; tests IQ-6, IQ-10, IQ-11, `EndpointAccessGuardTest` (17-12-2026, passing)
- [x] M3.3 Large-table list and search measurement (seed about 100k rows in a test, record time and plan; do not claim a 1 M figure). Done 17-12-2026 with `InquiryLargeTableMeasurementTest` (runs only with `-Dinquiry.measure=true`); the query plan was not captured (see section 14)
- [ ] M3.4 `upcraft-code-review` and `upcraft-security-review`; fix findings; OpenAPI snapshot (owner approval); docs (doc 05, doc 04, module page, `AGENTS.md`, ADR-0017 line, parent plan checklist). **Review by reading done 17-12-2026 (no defect needing a code change; three low items); OpenAPI snapshot copied 17-12-2026; docs go to Gemini (GP-7) and are not done; the search decision below is open.**
- [ ] M3.5 Owner approves commits; definition-of-done report (what ran, what did not, remaining risks)

## 14. Measured on 17-12-2026 (100,000 inquiries, one workspace)
`InquiryLargeTableMeasurementTest`, run with `mvn test -Dtest=InquiryLargeTableMeasurementTest -Dinquiry.measure=true`. One SQL statement seeded 100,000 rows as the database owner (20,000 `ASSIGNED`, 80,000 `NEW`, 2,000 with one assignee), then `ANALYZE`. Requests ran one at a time through MockMvc with a real sign-in token, a throw-away Postgres container, 3 warm-up runs and 20 timed runs, page size 20. These are test-machine figures, not production figures, and include MockMvc and the access check.

| Scenario | median | p95 | statements | matches |
|---|---|---|---|---|
| list, first page | 90 ms | 115 ms | 9 | 100,000 |
| list, last page (offset 99,980) | 135 ms | 146 ms | 9 | 100,000 |
| filter by status | 74 ms | 91 ms | 9 | 20,000 |
| filter by category OPEN | 75 ms | 85 ms | 10 | 80,000 |
| filter by assignee | 92 ms | 118 ms | 9 | 2,000 |
| sort by requester name | 137 ms | 154 ms | 9 | 100,000 |
| search text that matches every row | 109 ms | 147 ms | 9 | 100,000 |
| **search, rare name text** | **279 ms** | **358 ms** | 8 | 11 |
| **search, number prefix** | **265 ms** | **319 ms** | 9 | 100 |
| **search, email prefix** | **276 ms** | **287 ms** | 8 | 1 |
| summary | 65 ms | 75 ms | 8 | n/a |

Reading:
- **Met (p95 under 300 ms):** list, deep page, status, category, assignee, sort, summary.
- **Missed:** a search that matches few rows takes about 270 ms median and 320 to 360 ms p95. A search that matches every row is fast (109 ms). Time does not depend on how many rows match, and it is the same for the number and email searches, which are prefix searches. This fits one pass over all 100,000 rows of the workspace, because the condition ORs five columns, so no index can serve any of them. **This is inferred from the timings; the query plan was not captured.**
- **Consequence:** at 1,000,000 rows the same search would take about ten times longer if the pattern holds (not measured). The email index `idx_inquiry_tenant_email` is probably never used by the search for the same reason (inferred), and as written it could not serve `LIKE 'abc%'` under a non-C collation.
- **Statements per request are 8 to 10 and do not grow with the data or the page** (no per-row query). They include the sign-in and access lookups of the test path, so they are not the endpoint's own count; `InquiryQueryCountTest` at service level is still to write.
- **Not measured:** 1,000,000 rows, several users at once, a cold cache, a production-sized database, the query plans.

**Open decision (owner):** (A) accept the search as is for now and re-measure when a workspace nears 100k inquiries; (B) change the search so a number-like or email-like text uses only prefix conditions and add prefix-capable indexes (smaller change, keeps name search slow); (C) add `pg_trgm` and trigram indexes (fixes name, subject and company search; needs a decision about the database extension and who may create it). **Decision (owner, 17-12-2026): A.** The search is accepted as it is; this table is the recorded limit; re-measure when a workspace nears 100,000 inquiries. Risk accepted: a few-match search is slow (about 270 ms median at 100k rows) and grows with the workspace. B and C stay open for later; both change the search indexes in a new migration, not in the committed `V12`.

## 15. Not Verified by This Plan
Updated 17-12-2026: the list, filters, search and summary were measured at 100,000 rows (section 14). Still not verified: the query plans, anything above 100,000 rows, concurrent load, and the points below that were not re-checked. Original note: nothing here had run. Specifically: the `AssignmentServiceImpl` transaction behaviour, the Business search pattern, every statement count and timing, the search speed at volume, whether the existing `ErrorCode` values already cover the new cases, and whether `ModularityTest` accepts the planned dependencies. Effort is my estimate, not a measurement: about one to two weeks for one experienced developer for M3.1 to M3.5 including the review.
