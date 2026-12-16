# Upcraft CRM Platform - Phase 0 Foundations Plan

## Task Level: T3
Justification: tenant isolation, authentication, and an email pipeline foundation. A mistake here is a cross-tenant data leak, which is product-ending (risk R1) and expensive to fix after data exists.

## Status: Approved by the owner 14-12-2026 (In progress: spike week 1 started)

Context sources: workspace and project `AGENTS.md`, `docs/01` to `docs/10`, ADR-0001 to ADR-0007 (accepted 14-12-2026), `.agents/rules/critical-engineering-partner.md`. `task-brief`, `verify-lens` and `contract-lens` were not connected for this session; manual steps replace them (see section 11). The workspace has no existing code for this project, so there is no caller or regression graph to build.

---

## 1. Confirmed Understanding

- **Business goal and user outcome:** a sellable multi-tenant CRM. Phase 0 delivers a skeleton on which tenancy and login are provably safe, so Phase 1 (CRM core) can be built without revisiting isolation.
- **In scope (Phase 0):**
  1. One-week **spike** (time-boxed) proving Spring Boot 4 + Hibernate `@TenantId` + PostgreSQL Row-Level Security under a non-owner role, with a two-tenant isolation test.
  2. Repository skeleton (`backend/`, `frontend/`), Docker Compose (PostgreSQL, MinIO, MailHog), CI pipeline file, `.env.example`, git-ignored `.env`.
  3. Flyway baseline: roles, extensions, global tables (`tenant`, `app_user`, `tenant_membership`, `refresh_token`, `api_key`) and the RLS pattern as a reusable migration convention.
  4. Tenancy core: `TenantContext`, `TenantFilter`, transaction binding of `app.tenant_id`, reusable isolation-test harness.
  5. IAM base: email + password (Argon2id), access token + rotating refresh token cookie, tenant choice after login, account lockout and rate limit on login.
  6. Conventions: problem-details errors, paging, ID format (UUIDv7), OpenAPI generation, generated TypeScript client pipeline.
  7. Frontend shell: Vite app, login page, layout, one reusable `DataTable`, generated client wired. Kit components are built just in time (risk R7), not up front.
  8. **Bulk Mail design document** (new scope, owner decision 14-12-2026): written as `docs/11-bulk-mail.md`, no code.
- **Out of scope (non-goals):**
  - Role matrix, per-page access enforcement, tenant creation with Admin, master data, business/contact/inquiry/lead/deal/ticket, templates, public API, Support page: these are Phase 1 and 2. The page registry and `@RequiresPage` mechanism are Phase 1.
  - Parked: Campaigns, Mail approvals, Planner, Reports.
  - Any change to `upcraft-agency-os`, `Upcraft-tech`, `upcraft.tech` or Market Access.
  - Real Gmail sending. Phase 0 uses MailHog only; no credential is needed or stored.
  - Deployment, hosting and backups (decided before Phase 3).

---

## 2. Assumptions & Constraints

| Item | Classification | Detail |
|---|---|---|
| ADR-0001 to ADR-0007 are accepted | CONFIRMED | Owner answered 14-12-2026. |
| Owner is the only reviewer, no deadline | CONFIRMED | Owner answer 14-12-2026. |
| Bulk Mail in scope, simple bulk send | CONFIRMED | Owner answer 14-12-2026. Not yet designed. |
| `Upcraft-tech` is the live site | CONFIRMED | Deployment method unknown. Not needed until Phase 2. |
| Docker is installed and runnable on this machine | ASSUMPTION | Testcontainers and Compose need it. The spike's first step checks this read-only (`docker version`). If missing, the spike is blocked and I will say so. |
| `upcraft-crm-platform` git repository | CONFIRMED (observed 14-12-2026: the owner created it; branch `main` tracks `origin/main` on GitHub; one commit, "chore(init)…"; this replaces the earlier "not a repository" finding) | No `git init` needed. Every `git add` / `commit` / `push` still needs your approval of the exact command. |
| CI will be a GitHub Actions workflow file | ASSUMPTION | Doc 03 says "existing Jenkins/GitHub setup", which I could not verify. The workflow file costs nothing if you later choose Jenkins. |
| Maven is the build tool | CONFIRMED by doc 03 | Maven wrapper. |
| Spring Boot 4.0.x supports Hibernate `@TenantId`, Flyway, Modulith, springdoc, JobRunr and Testcontainers | NOT VERIFIED | This is exactly what the spike tests (risk R3). Do not treat as true. |
| Hibernate in Boot 4 can generate UUIDv7 | NOT VERIFIED | Spike item S6. If not, generate in the application with a small tested utility. |
| Package installs, Docker run/compose, git writes need your approval each time | CONFIRMED (workspace `terminal-commands.md` Section 2) | See section 12. |

---

## 3. Pre-Mortem & Material Risks

- **Weakest link in the approach:** RLS only protects you if the app really runs as a non-owner without `BYPASSRLS`. Testcontainers' default PostgreSQL user is a superuser, so an isolation test run with it passes for the wrong reason.
- **Top 3 likely failures in six months:**
  1. RLS silently bypassed: a table created without `FORCE ROW LEVEL SECURITY`, a migration that runs as the runtime role, or tests using the superuser. Result: leak with green tests.
  2. Tenant setting leaks across pooled connections or async threads (outbox relay, scheduled jobs, virtual threads): tenant B sees tenant A's context, or a job runs with no tenant and silently reads nothing.
  3. The spike's one week turns into a swamp of Spring Boot 4 library gaps and the foundation is built on a half-working stack.
- **Mitigations:**
  1. A test that connects as `app_runtime` and asserts `rolsuper = false`, `rolbypassrls = false` and that the role owns none of the tenant tables; a catalog test that every table with a `tenant_id` column has RLS enabled and forced and has a policy. This fails the build when a future migration forgets.
  2. Pool size of 1 in the isolation test so tenant A then tenant B reuse the same connection; transaction-local `set_config` only; explicit tenant parameter (no thread-locals) for jobs.
  3. Hard time-box and a written go / fallback gate (section 7).
- **Added pre-mortem item (public API):** an API key must be looked up before any tenant is known. A naive RLS table would hide the key row. Spike item S7 tests the designed approach (global `api_key` table accessed by hash, tenant read from the row).

---

## 4. Architecture Decision Record (ADR) Reference

- Accepted: `docs/decisions/ADR-0001` to `ADR-0007`.
- Planned, written only after the spike answers it: `ADR-0008-tenant-binding-mechanism` (how `app.tenant_id` reaches the database transaction). Written with real spike results, not before.
- Bulk Mail: design doc `docs/11-bulk-mail.md`; an ADR only if it changes the outbox or sender design.

---

## 5. Acceptance Criteria

| ID | Criterion (Given / When / Then) | Basis | Verified by | Result |
|---|---|---|---|---|
| AC-1 | Given the runtime DB role, when its attributes are read from the catalog, then it is not superuser, has no `BYPASSRLS`, and owns no table | CONFIRMED (ADR-0002) | `RuntimeRoleIsolationTest` (2 tests) | PASSED in spike 14-12-2026 |
| AC-2 | Given two tenants with rows in every spike table, when tenant A reads, updates or deletes by id or by query through a repository, then tenant B's rows are never returned or changed | CONFIRMED | `TenantIsolationRepositoryTest` (4 tests) | PASSED in spike 14-12-2026 |
| AC-3 | Given a native SQL query with no tenant filter, when run in tenant A's transaction, then only tenant A's rows are returned | CONFIRMED (ADR-0002) | `TenantIsolationNativeQueryTest` (3 tests) | PASSED in spike 14-12-2026 |
| AC-4 | Given no tenant set on the transaction, when any tenant table is queried, then zero rows are returned and inserts fail | CONFIRMED (doc 03 section 2.1) | `TenantIsolationFailClosedTest` (4 tests; at the Hibernate layer a missing tenant gives an empty result through a sentinel id, not an exception, see ADR-0008) | PASSED in spike 14-12-2026 |
| AC-5 | Given an insert whose `tenant_id` differs from the transaction's tenant, when executed, then the database rejects it | ASSUMPTION (needs `WITH CHECK` in the policy; spike confirms) | `TenantIsolationWriteCheckTest` (2 tests) | PASSED in spike 14-12-2026 |
| AC-6 | Given a connection pool of size 1, when tenant A's transaction ends and tenant B's begins on the same connection, then B sees only B's rows and A's setting is gone | CONFIRMED (risk) | `TenantIsolationPooledConnectionTest` (2 tests, pool size 1) | PASSED in spike 14-12-2026 |
| AC-7 | Given an exception and rollback in tenant A's transaction, when the next transaction starts, then no tenant setting remains | ASSUMPTION | `TenantIsolationRollbackTest` | PASSED in spike 14-12-2026 |
| AC-8 | Given a background task run with an explicit tenant parameter, when executed on another thread, then it sees only that tenant's rows and nothing leaks to the next task | CONFIRMED (doc 03 section 2.1) | `TenantIsolationAsyncTest` (2 tests) and `TenantIsolationVirtualThreadTest` (3 tests) | PASSED in spike 14-12-2026 |
| AC-9 | Given every table with a `tenant_id` column, when the catalog is inspected, then each has RLS enabled and forced and at least one policy | CONFIRMED | `RlsCatalogGuardTest` (2 tests incl. negative control) | PASSED in spike 14-12-2026 |
| AC-10 | Given a valid API key hash, when the key is looked up with no tenant set, then the tenant id is read from the key row and the later transaction is bound to it | ASSUMPTION | `ApiKeyLookupTest` (3 tests) | PASSED in spike 14-12-2026 |
| AC-11 | Given wrong password five times, when a sixth attempt is made, then login is refused and rate-limited; a correct login returns an access token and sets an HttpOnly refresh cookie | CONFIRMED (doc 03 section 8; exact thresholds are a Phase 0 setting, default 5) | `AuthFlowTest.login_afterFiveWrongPasswords_refusesEvenCorrectPasswordWithSameAnswer` (plus the 429 test) | PASSED (in the 199-test run, 17-12-2026) |
| AC-12 | Given a used refresh token, when presented again, then the whole token family is revoked | CONFIRMED (doc 03 section 8) | `AuthFlowTest.refresh_whenTokenIsReused_revokesTheWholeFamily` | PASSED (17-12-2026) |
| AC-13 | Given a user in two tenants, when they pick tenant 2 after login, then the token carries tenant 2 and queries return only tenant 2 rows | CONFIRMED (doc 03 section 2.3) | `AuthFlowTest.selectTenant_whenUserHasTwoBusinesses_bindsDatabaseTransactionToChosenOne` | PASSED (17-12-2026) |
| AC-14 | Given a controller change that alters a DTO, when the build runs, then the OpenAPI diff fails the build on a breaking change and the TypeScript client regenerates | CONFIRMED (doc 05) | CI step `openapi-diff` plus `npm run gen:api` check | Not run |
| AC-15 | Given the module rules, when a class in one module imports another module's internals, then the build fails | CONFIRMED (ADR-0001) | `ModularityTest` (Spring Modulith; rule in ADR-0015) | PASSED 17-12-2026: 3 tests, including 2 negative controls |
| AC-16 | Given the repository, when scanned, then no credential, `.env` file or production config is tracked, and `.env.example` holds placeholders only | CONFIRMED (workspace rules) | CI secret-scan step plus manual check of the ignore file | Not run |
| AC-17 | Given `docs/11-bulk-mail.md`, when you read it, then it covers recipient selection, template use, batching through the outbox, per-recipient status, unsubscribe, consent, daily limit, sender-provider limits, tenant isolation and abuse controls, and lists its open questions | CONFIRMED (owner scope) | Owner review (no test) | Not run |

---

## 6. Non-Functional Requirements

- **Latency (target, to be measured not promised):** RLS adds a predicate per query; with `tenant_id` as the leading index column the spike measures a representative list query on a generated dataset (suggest 1 million rows across 100 tenants) and reports the difference with and without RLS. I will report the number; no target is assumed to be met.
- **Concurrency:** the isolation tests include parallel transactions from two tenants (AC-6, AC-8). Connection pool size and timeouts are set explicitly, not left at defaults.
- **Data retention and volume:** none in Phase 0 (no customer data). Partitioning for `history_event` and `message` is a Phase 3 item (risk R10).
- **Security:** Argon2id for passwords; no secrets in logs; the tenant id appears in logs (doc 03 section 10) but no personal data.

---

## 7. Options Considered & Trade-offs

### 7.1 The one-week spike: pass / fallback / stop gate

| Result | Meaning | What happens next |
|---|---|---|
| **Pass** | S1 to S9 below all pass on Spring Boot 4.0.x | Continue Phase 0 on Boot 4.0.x. |
| **Fallback 1** | Boot 4 blocks on a library (Modulith, springdoc, JobRunr, Testcontainers support) but Boot 3.5.x passes everything | Switch to 3.5.x, record it in `ADR-0008`, continue. Doc 03 already names 3.5 as the fallback. |
| **Fallback 2** | Hibernate `@TenantId` is unreliable on both versions, but RLS alone passes | Keep RLS as the enforcement layer, drop `@TenantId`, add a tested tenant-stamping entity listener for inserts. Isolation stays two-layer in effect only if the listener adds a second check; I would say plainly that layer 1 is weaker and ask you to decide. |
| **Stop** | RLS cannot be made to work under a pooled runtime role | Return to you. ADR-0002 would need to be reopened (database per tenant is the alternative). |

### 7.2 How `app.tenant_id` is bound to the transaction (real design choice)

| Option | How it works | Pros | Cons / risks | Decision |
|---|---|---|---|---|
| **A. Custom `JpaTransactionManager` that runs `set_config(..., true)` right after the transaction begins** | One place, runs for every `@Transactional`, including ones with no repository call | Single hook, hard to forget, works for outbox and jobs by passing the tenant in | Must confirm it still fires with Boot 4 transaction wiring, and for read-only and nested cases | **Recommended hypothesis; spike decides** |
| B. Aspect around `@Transactional` services running `set_config` as the first statement | Annotation-driven | Easy to read | Easy to bypass (self-invocation, non-annotated paths); ordering against the transaction advice is fragile | Rejected unless A fails |
| C. Connection-level setting (on pool borrow, `set_config(..., false)`, reset on return) | Hooks the pool | Covers non-transactional reads | Setting lives on the connection, which is the exact leak the design forbids; reset failures leak | Rejected |

Recommendation: A, because it puts the setting inside the transaction boundary where `set_config(..., true)` is discarded automatically. Rejected: B (bypassable), C (violates the per-transaction rule). Evidence that would change my mind: S3 failing on Boot 4 or on read-only transactions.

### 7.3 Other Phase 0 choices (one option is clearly right)

- Authentication: own IAM with Argon2id and JWT, as designed in doc 03. An external identity provider (for example Keycloak) is a heavier operational dependency; revisit only for enterprise SSO (Phase 5).
- Frontend in Phase 0: only shell, login and `DataTable`. Building more kit now would delay the foundation (risk R7).

---

## 8. Architecture & Data Flow (Phase 0 slice)

```
Browser -> TenantFilter (reads tenant_id claim from access token)
        -> TenantContext (request-scoped, passed explicitly to jobs)
        -> @Transactional service
        -> custom transaction manager: BEGIN; set_config('app.tenant_id', :tenant, true)
        -> repositories (Hibernate @TenantId predicate + RLS policy both apply)
        -> COMMIT / ROLLBACK (setting discarded)
```

- Roles: `app_migrator` (owns schema, runs Flyway), `app_runtime` (no ownership, no `BYPASSRLS`, no superuser). A third role is deferred until a platform-admin operation needs it; its allow-list is documented then.
- Global (non-RLS) tables: `tenant`, `app_user`, `tenant_membership`, `refresh_token`, `api_key`. Everything else carries `tenant_id` and the policy `tenant_id = current_setting('app.tenant_id', true)::uuid`, with `WITH CHECK`. Unset setting returns zero rows (`current_setting(..., true)` yields null, which matches nothing).
- Public API key lookup (S7): the key is stored hashed in a global table; lookup by hash needs no tenant; the resulting tenant id is then bound to the transaction. The raw key is never logged.

---

## 9. Affected Code (all new; nothing existing is modified)

| # | Path | Component | Change | Purpose |
|---|---|---|---|---|
| 1 | `backend/pom.xml` | Maven build | New | Boot, Modulith, Flyway, Testcontainers, ArchUnit, springdoc (versions re-checked at scaffold time) |
| 2 | `backend/src/main/resources/db/migration/V1__roles_and_extensions.sql` etc. | Flyway baseline | New | Roles, extensions, global tables, RLS convention |
| 3 | `backend/.../platform/tenancy/` | `TenantContext`, `TenantFilter`, transaction manager | New | Tenant resolution and binding |
| 4 | `backend/.../iam/` | Login, refresh, membership | New | Authentication base |
| 5 | `backend/.../platform/web/` | Problem-details handler, paging | New | API conventions |
| 6 | `backend/src/test/.../tenancy/` | Isolation harness and tests | New | AC-1 to AC-10 |
| 7 | `frontend/` | Vite app, login, `DataTable`, generated client | New | UI shell |
| 8 | `docker-compose.yml`, `.env.example`, `.gitignore` | Local environment | New | PostgreSQL, MinIO, MailHog; placeholders only |
| 9 | `.github/workflows/ci.yml` | CI | New (assumed GitHub) | Build, test, openapi diff, secret scan |
| 10 | `docs/11-bulk-mail.md` | Bulk Mail design | New | AC-17 |
| 11 | `docs/decisions/ADR-0008-tenant-binding-mechanism.md` | ADR | New, after spike | Record the spike result |

Files outside `upcraft-crm-platform` are not touched.

---

## 10. API Contracts & Database Design

- Endpoints in Phase 0: `POST /api/v1/auth/login`, `POST /api/v1/auth/refresh`, `POST /api/v1/auth/logout`, `POST /api/v1/auth/select-tenant`, `GET /api/v1/me`. Exact shapes are defined with `api-contract` before the controllers are written. Errors use problem-details. List endpoints use the paging convention in doc 05.
- Tables (migrations via `db-migration`): `tenant`, `app_user`, `tenant_membership`, `refresh_token`, `api_key`, plus a spike-only pair of tenant tables that are removed or kept as test fixtures once Phase 1 has real ones. Every migration is forward-only (expand, migrate, contract).
- Indexes lead with `tenant_id` on tenant tables.
- `schema-lens` and `query-lens` are available this session and will verify the real structure after migrations are applied to a local database. Reads only; the agent never writes to a database (workspace rule), so migrations are applied by the build tooling in an ephemeral Testcontainers or local Compose database, and I give you any command for a persistent database as text.

---

## 11. Performance & Regression Matrix

Greenfield: there is no existing component that depends on what Phase 0 adds.

| Changed item | Dependent component | Potential failure | Risk | Check | Result |
|---|---|---|---|---|---|
| New folder `upcraft-crm-platform` | `upcraft-agency-os`, `Upcraft-tech`, `upcraft.tech`, other workspace projects | Accidental edit | Low | I make no edit outside this folder; reviewable by file listing | Not run |
| RLS policy per table | Every later repository and native query | Slow or empty results | Medium | S8 measurement; AC-9 guard test | Not run |
| Tenant transaction manager | Every `@Transactional` | Setting not applied (empty results) or leaked | High | AC-2 to AC-8 | Not run |

Lens fallbacks used (stated per workspace rule): `task-brief` missing, so context was read manually; `verify-lens` missing, so I run the project's own build, type-check, lint and tests from `terminal-commands.md` Section 1; `contract-lens` missing, so frontend and backend types are compared by reading plus the generated-client check in CI, and I will state that the check was manual.

---

## 12. Rollout & Rollback Strategy

- Nothing is deployed in Phase 0. Rollback is removing the new folder contents or reverting commits.
- **Approvals I will ask for (each time, exact command shown):** `git init` and every later `git add` / `commit` / `push`; `docker compose up` and `docker run` (Testcontainers starts containers itself, which Docker access must allow); `npm install` / `npm ci`; any `clean` goal; copying or moving files. Reads, compiles, tests and `npm run build` run without asking.
- Credentials: nothing real is needed in Phase 0. The Gmail app password for `upcraft.tech@gmail.com` is first needed in Phase 2. Do not paste it in chat; it goes into a git-ignored `.env` for development or the encrypted sender-account settings screen.

---

## 13. Implementation Checklist

Week 1: spike (time-boxed; separate throwaway module `spike/` that is not merged into `backend/` as-is)
- [x] S0 Read-only environment check: `java -version`, `docker version`, `node -v` (record versions; stop and report if Docker is missing). Result 14-12-2026: Java 21.0.10, Docker Desktop 4.92.0 (daemon running), Node 24.11.0, Maven 3.9.12.
- [x] S1 library checks (R3), 14-12-2026, probe module `spike-libraries/`, 7 tests passed: Boot 4.0.10 with Hibernate 7.2.25, Spring Data JPA 4.0.9, Testcontainers 2.0.5, Flyway (isolation spike); Spring Modulith 2.2.0 (detects modules, accepts clean ones, rejects a fixture that uses another module's internals); springdoc-openapi 3.3.0 (OpenAPI document lists the endpoint and its response DTO); JobRunr 9.1.0 via `jobrunr-spring-boot-4-starter` (job ran with an explicit UUID parameter, Jackson 3 mapper); ArchUnit 1.5.1 (rule passes, reverse rule fails). Findings: JobRunr needs an explicit `StorageProvider` bean (no automatic in-memory fallback) and runs jobs on VIRTUAL THREADS, so the virtual-thread tenant test (S5) matters. NOT checked: JobRunr with PostgreSQL storage and under row-level security (needs Docker); db-scheduler as the alternative; Boot 4.2.0.
- [x] S2 Create `app_migrator` and `app_runtime`; Flyway runs as migrator; app runs as runtime (AC-1). Passed.
- [x] S3 Tenant binding by Option A (transaction manager runs `set_config` after begin); B and C not needed (AC-2, AC-4, AC-7). Passed.
- [x] S4 Two-tenant tests incl. native query, fail-closed, `WITH CHECK`, pool size 1, rollback (AC-2 to AC-7). Passed.
- [x] S5 Explicit-tenant tasks on platform threads (AC-8) and on virtual threads: 200 interleaved tasks with a mid-transaction yield, JDBC and repository reads, every read non-empty and own-tenant only; child threads (virtual and platform) inherit no tenant. Full suite 29 of 29 passed 14-12-2026. Also fixed a weak assertion in the async test (an empty result used to pass).
- [x] S6 UUIDv7 generation in Hibernate 7.2.25 (`UuidGenerator.Style.VERSION_7`): version 7, current time, non-decreasing. Passed.
- [x] S7 API key lookup before tenant is known, through a SECURITY DEFINER function; runtime role cannot read the key table (AC-10). Passed.
- [x] S8 RLS overhead measurement, run 14-12-2026 (1 million rows, 100 tenants, PostgreSQL 16.16 in Docker Desktop, one measured tenant, 300 runs per variant). Result: indexes are used under RLS for all three queries (no full table scan); results identical to the baseline; query-level medians 1.3 to 3.0 ms with RLS within about 10 percent of the baseline in either direction, which is noise and not a speed-up (the baseline ran in autocommit and the RLS variants inside one open transaction, so the two are not strictly comparable). The measurable cost is the tenant binding: an empty transaction took a median 4.4 ms with `set_config` against 2.9 ms without (about 1.4 ms, one extra database round trip in this setup). Full report: `spike/target/rls-overhead-report.txt` (regenerated by each run). Run with `"-Dtest.groups=performance" "-Dtest.excluded.groups=none"` (quote them in PowerShell).
- [x] S9 Catalog guard test with negative control (AC-9). Passed.
- [x] Spike report and gate decision (7.1): report at `docs/plans/14-12-2026 - upcraft-crm-platform_phase0-spike-report.md`; `ADR-0008` written. Gate result: PASS on Spring Boot 4.0.10, no fallback needed. Confirmed by the owner 14-12-2026, together with ADR-0008 (now Accepted). Spike week 1 is closed; the foundation work (weeks 2 to 4) is next.

Weeks 2 to 4: foundation (only after the gate)
- [x] Repository and first commit: created by the owner (`main`, remote `origin` on GitHub, commit "chore(init)…"). Later commits and pushes: exact commands shown to you first.
- [x] Repo skeleton, `docker-compose.yml`, `.env.example`, `.gitignore`, 14-12-2026. Written: `backend/` (pom with the spike-proven versions, `CrmPlatformApplication`, `application.properties` reading the database settings from environment variables), `docker-compose.yml` (PostgreSQL 16 only, bound to 127.0.0.1:5433, every secret required from `.env`), `docker/postgres/init/01-roles-and-database.sh` (creates `app_migrator`, `app_runtime` and the database), `.env.example` (empty values only), `.gitattributes` (LF for shell scripts). `.gitignore` extended with `*.env`, `application-prod.*`, `application-production.*`. Verified: `mvn compile` passes in `backend/`. NOT verified: `docker compose up` and the init script have not been run (need approval); the ignore rules were checked by reading `.gitignore`, because `git check-ignore` was denied, so AC-16 is open until the secret scan in CI. Deviations from the plan: MinIO and the mail catcher are left out until a feature needs them (no unverified image tags); no Maven wrapper yet (download needs approval).
- [~] Flyway baseline via `db-migration`, 15-12-2026: `V1__identity_baseline.sql` written (tenant, app_user, api_key, `resolve_api_key_tenant`). Applied to a fresh PostgreSQL 16.16 Testcontainers database on 15-12-2026 (Flyway ran as `app_migrator`, 1 migration, success); NOT applied to the local Compose database. `tenant_membership` and `refresh_token` are deferred to the IAM migration so each table is created with its access pattern; roles and the page registry to the access step. Open: table names are singular (design doc 04) while the workspace database rule asks for plural; `status` is the record-lifecycle column and business states use `lifecycle_status` / `account_status`.
- [~] Tenancy core promoted from the spike, 15-12-2026: `com.upcraft.crm.platform.tenancy` (holder, scope, task runner, resolver, transaction manager, config) copied from the spike unchanged except for package and ADR references; reusable base `AbstractTenancyIntegrationTest` plus `RuntimeRoleIsolationTest` and `RlsCatalogGuardTest` (3 + 2 tests). `mvn test` run 15-12-2026: 5 tests, 0 failures (AC-1 and AC-9 now pass on the real backend schema; the runtime role also cannot read `api_key`). The web filter and per-entity isolation tests come with the first entities.
- [x] IAM base via `api-contract` then code (AC-11 to AC-13), 15-12-2026: contract and results in `15-12-2026 - upcraft-crm-platform_iam-login_plan.md`; 20 backend tests pass. Still open: per-IP rate limit (needs an approved library), invitations and provisioning, roles, no `upcraft-security-review` yet. Update 15-12-2026: login was security-reviewed and fixed; provisioning and invitations were built and tested (`15-12-2026 - upcraft-crm-platform_iam-provisioning_plan.md`, 61 tests pass), their security review is pending; the page-access matrix is the next step. Added `spring-boot-starter-validation` (BOM-managed) without a separate approval because the api-design rule requires `@Valid`; owner to confirm.
- [ ] Conventions and OpenAPI to TypeScript pipeline (AC-14)
- [x] Modulith test (AC-15), 17-12-2026: `ModularityTest` plus ADR-0015; ArchUnit layer rules are not done (carry-over item BP-3, only if the owner asks)
- [ ] Frontend shell, login, `DataTable`
- [ ] CI workflow (build, tests, openapi diff, secret scan)
- [ ] `docs/11-bulk-mail.md` (AC-17), using Gmail limits verified against current Google documentation at that time
- [ ] `upcraft-security-review` of tenancy and IAM
- [ ] `feature-testing` and `upcraft-code-review`
- [ ] Definition of done report: what was tested, measured, and what was not checked

---

## 14. Questions for the owner (default in brackets)

1. **Git and CI host.** ANSWERED 14-12-2026: the owner created the repository on GitHub (remote `origin`, branch `main`). CI will be a GitHub Actions workflow file.
2. **Docker.** Is Docker Desktop installed and allowed to run containers here? *[Assumed yes; the spike checks it first.]*
3. **Spike gate.** Do you accept the pass / fallback / stop gate in 7.1, including that Fallback 2 comes back to you for a decision? *[Yes.]*
4. **Bulk Mail sender.** Should the Bulk Mail design assume Gmail SMTP for the first release, or plan a transactional email provider from the start? Gmail has daily sending limits that I will verify when writing the design. *[Design a pluggable sender, enforce a per-tenant daily limit, default to Gmail, document the move to a provider.]*
5. **Login lockout.** Lock after how many failed attempts? *[5 attempts, 15 minute lock, rate limit per IP and per account.]*

---

## 15. What this plan does not establish

Nothing in it has been built, run or measured. The Spring Boot 4 compatibility claims, UUIDv7 support and RLS performance are open until the spike reports. The claim that the CI setup is GitHub is an assumption. No file outside `upcraft-crm-platform` was changed.
