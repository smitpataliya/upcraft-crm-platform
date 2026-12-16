# upcraft-crm-platform - Backend carry-over (pending backend work) Plan

## Task Level: T2 (cross-cutting; BP-2 may change module boundaries, BP-4 to BP-7 add CI)
## Status: Approved by the owner 17-12-2026 with all default answers (questions 1 to 5). In progress: BP-1, BP-2 (committed `6437fbb`), BP-10 and BP-4 to BP-6 (both uncommitted; the CI files not yet run on GitHub) are done; next BP-8.

Scope (confirmed by the owner on 17-12-2026, section 7 question 1): this plan covers the **backend work that is still open on modules that already exist** (tenancy, IAM, audit, Business and Contacts) plus the foundations that Phase 0 promised and never got (module-boundary test, backend CI, secret scan, OpenAPI drift gate). It does **not** cover the Inquiry module (master lists engine and transactional outbox), the bulk-mail send, the public inquiry API or tickets. Those are new modules and get their own plans.

Sources read: `docs/plans/14-12-2026 ... phase0-foundations_plan.md`, the five IAM and Business plans, ADR-0001 to ADR-0014, `docs/modules/business-and-contacts.md`, `docs/07-roadmap-risks-open-questions.md`, the backend `pom.xml`, `backend/src/test`, `.github/workflows/`, `git log`, and the local test reports in `backend/target/surefire-reports`.

## 1. Confirmed Understanding

### 1.1 What is already done (checked against code and git, not against the plans' own status lines)
| Item | Evidence |
|---|---|
| Tenancy core, RLS, login, provisioning, access matrix, users and invitations, audit log, Business and Contacts backend | Commits `8f1fbb9`, `b807a51`, `af4f90d`, `ad1aa19`, `41fbd28`, `f605e8d` |
| Security reviews of login, provisioning, access matrix, users and invitations, Business and Contacts | Review sections in each plan (login 4a, provisioning section 15, access-matrix section 14, users-invitations section 15, Business and Contacts 6b) |
| Backend test suite on Docker | Every integration test extends `AbstractTenancyIntegrationTest`, which starts a Testcontainers `postgres:16-alpine`. The local reports in `backend/target/surefire-reports` (16-12-2026 22:47 to 22:50) show **41 test classes, 196 tests, 0 failures, 0 errors, 0 skipped**, and they include the tests added by the security fixes (`BusinessContactConcurrencyTest`, `GlobalExceptionHandlerDatabaseErrorTest`, `ContactPrivacyTest`). A fresh run on 17-12-2026 is recorded in section 1.3. |

### 1.2 What is open (the gaps this plan closes)
| # | Gap | Evidence |
|---|---|---|
| G1 | **No module-boundary test exists.** Phase 0 AC-15 ("a class in one module imports another module's internals, then the build fails") and the Business and Contacts plan ("checked by the existing module test") both assume one. `spring-modulith-starter-test` and `archunit-junit5` are in `pom.xml`, but nothing under `backend/src` uses `ApplicationModules`, `@ApplicationModule`, `@NamedInterface` or an ArchUnit rule. ADR-0001 (modular monolith) is therefore not enforced. | grep over `backend/src`: no match. `ContactServiceImpl` and `ContactBusinessDependents` import `com.upcraft.crm.business.service.*`, a sub-package. |
| G2 | **No backend CI.** `.github/workflows/` holds only `frontend.yml` (paths `frontend/**`). A backend change is not built or tested on a pull request. Phase 0 asked for "build, tests, openapi diff, secret scan". | `git ls-files .github` |
| G3 | **The OpenAPI snapshot is not gated.** `OpenApiDocumentTest` writes `backend/target/openapi/openapi.json`; copying it to `frontend/openapi/openapi.json` is a manual step. Nothing fails when the committed snapshot differs from the backend (AC-14). The frontend `api:check` only checks the generated types against the snapshot, not the snapshot against the backend. | `OpenApiDocumentTest` lines 23 to 32 and 89 |
| G4 | **No secret scan** in CI (AC-16). `.env.example` is tracked and `.gitignore` covers `.env`; that part is fine. | `git ls-files` |
| G5 | **No dependency vulnerability scan, TLS/HSTS review or load test.** The login review (section 4a) lists them as "not covered by that review and still open". | login plan, line 83 |
| G6 | **No single security review of tenancy and IAM as a whole.** The Phase 0 checklist box is unchecked; reviews so far were per step. | Phase 0 plan, checklist |
| G7 | **Users-invitations finding 1 is unfixed** (Low-Medium, email squatting: an Admin can create an INVITED account for any address, which then blocks that address from being provisioned as a new business Admin). Finding 2 (mail relay, 50 a day per business) was accepted for release 1. | users-invitations plan, section 15 |
| G8 | **Real SMTP never exercised.** STARTTLS is now required (`starttls.required=true`, `ssl.checkserveridentity=true`) but "not run against a real server". | same section, finding 3 |
| G9 | **Documentation disagrees with itself.** Examples: the provisioning plan says "not yet security-reviewed, not committed"; the access-matrix and users-invitations plans say commit pending; ADR-0011 says the review is still to do; `docs/modules/business-and-contacts.md` says "tests ran against a local PostgreSQL, not Docker"; the Phase 0 table shows AC-11 to AC-13 as "Not run" although `AuthFlowTest` exists; `docs/architecture.md` lists business and contact as planned; ADR-0014 is still "Proposed" although the owner answered "all as recommended" for the six questions. All of those are stale relative to git. | the files named |
| G10 | **`docs/11-bulk-mail.md` does not exist** (AC-17). It is the design prerequisite for enforcing `emailUnsubscribed` (stored, never enforced) and for the outbox. | `git ls-files docs` |
| G11 | **Nothing measures list and search speed at the stated limits** (5,000 businesses, 20,000 contacts per workspace). The module doc defers a trigram index "when measurements ask for it"; I found no measurement. | module doc, Known limits |

### 1.3 Fresh baseline (17-12-2026)
`mvn -f upcraft-crm-platform/backend/pom.xml test` on Docker: run on 17-12-2026 (about 00:02), before `ModularityTest` existed: **196 tests, 0 failures, 0 errors, 0 skipped, BUILD SUCCESS, 3 min 36 s**. This matches the 16-12-2026 reports. BP-1 is done.

### 1.4 In scope
BP-1 to BP-12 below. Everything is backend, build or documentation.

### 1.5 Out of scope (non-goals)
Inquiry, master lists, outbox, bulk-mail send, public inquiry API, tickets, templates, the frontend (it has its own completion plan), production deployment and hosting, anything that writes to a database by hand, `.env` files, the 59 CRLF frontend files.

## 2. Assumptions and Constraints
| Item | Class | Detail |
|---|---|---|
| Java rule files must be read before editing any `*.java` | CONFIRMED (workspace `CLAUDE.md`) | `java-language`, `java-naming-structure`, `spring-layers`, `api-design`, `security-logging`, `spring-security`, `performance-scalability`; entities and migrations also need `database-entities`; tests need `testing`; `pom.xml` needs `build-resilience`. |
| No new dependency without approval | CONFIRMED | BP-2 and BP-3 need none: Modulith test support and ArchUnit are already in `pom.xml`. BP-6 and BP-7 may need a CI action or tool: approval required first. |
| Never write to a database; schema changes only through a migration file | CONFIRMED | BP-9 may need a migration (Flyway `V8`); it is written, never run by hand. |
| Never read production env or config files | CONFIRMED | |
| Git writes (add, commit, push) only after the owner approves the exact commands | CONFIRMED | `gh` is not installed; pull requests are opened in the browser. |
| The branch has 6 commits that are not on `origin/feat/development` (`6162973`, `41fbd28`, `f605e8d`, `9018d3f`, `abe7360`, `8eafe35`) | CONFIRMED (`git log origin/feat/development..HEAD`) | The pull request will carry all six; BP-10 documents them. |
| `task-brief`, `contract-lens`, `verify-lens`, `schema-lens` and `query-lens` tools | `task-brief`, `contract-lens`, `verify-lens` failed to connect in this session; the other lenses were not needed | Use `mvn` and the project's own commands. |

## 3. Pre-Mortem and Material Risks
- **Weakest link: BP-2.** The module test will probably fail on the first run (Contact imports `business.service.*`; `audit`, `iam`, `common` and `platform` are used by everything). The risk is to "fix" it by adding broad exceptions that make the test pass and mean nothing. Mitigation: run `verify()` first and record every violation; allow only the dependencies the design names; each allowed one needs a one-line reason in the test.
- **Failure modes:**
  1. BP-4 CI is slower or flakier than local (Testcontainers on a shared runner). Mitigation: same `mvn test` command, no retries that hide failures, a 20-minute timeout, and the first runs watched by the owner.
  2. BP-5 gate is too strict and blocks every contract-adding PR. Mitigation: the failing message names the one command that refreshes the snapshot.
  3. BP-9 changes behaviour of provisioning (an account that used to block now gets adopted). Mitigation: owner decision first (section 7), new tests for both the allowed and the refused case, and no change to accepted accounts that already have a membership.
- **Rollback:** every item is a separate small commit; CI files and tests can be reverted alone. Only BP-9 touches runtime behaviour and, if it needs a column or function change, adds a forward-only migration (no edited migrations).

## 4. ADR Reference
- BP-2: if `verify()` forces a boundary rule that differs from ADR-0001 (for example named interfaces or moving the two lookup interfaces to the module root), record it as an amendment to ADR-0001 or a new `ADR-0015-module-boundaries.md`. Not needed if the test passes with only package-info annotations.
- BP-10: ADR-0014 changes from Proposed to Accepted (owner's decision, already given as "all as recommended"; I edit the status only when the owner confirms).

## 5. Acceptance Criteria
| ID | Criterion (Given / When / Then) | Basis | Verified by | Result |
|---|---|---|---|---|
| BP-1 | Given Docker is running, when `mvn test` runs on the branch, then 0 failures and the count is recorded | CONFIRMED | `mvn test` | Section 1.3 |
| BP-2 | Given a class in one module imports another module's non-public type, when the build runs, then the test fails and names the class | CONFIRMED (AC-15, ADR-0001) | `ModularityTest` (`ApplicationModules.of(CrmPlatformApplication.class).verify()`) plus one negative control that proves it detects a violation | **Passed 17-12-2026**: 3 tests (real check + 2 negative controls); full suite 199 tests, 0 failures |
| BP-3 | Given the layering rules in the workspace rules, when the build runs, then a controller using a repository, an entity returned from a controller, or a field-injected bean fails the build | ASSUMPTION (optional; owner may skip) | `ArchitectureRulesTest` (ArchUnit) | Not run |
| BP-4 | Given a pull request that changes `backend/**`, when it is opened, then a workflow builds and runs `mvn test` on Docker and its result shows on the pull request | CONFIRMED (Phase 0) | `.github/workflows/backend.yml`, first run watched | Written 17-12-2026, YAML parses; **not run on GitHub yet** (needs a push; the owner watches the first run) |
| BP-5 | Given the committed `frontend/openapi/openapi.json` differs from what `OpenApiDocumentTest` generates, when CI runs, then it fails with the refresh command in the message | CONFIRMED (AC-14) | CI step comparing the two files | Written 17-12-2026 as a step of `backend.yml` (line endings ignored; the message names the refresh steps). Locally the generated file and the snapshot are identical. The failing path has not been exercised on GitHub |
| BP-6 | Given a tracked file holds a credential-shaped value or an `.env` file other than `.env.example`, when CI runs, then it fails | CONFIRMED (AC-16) | CI secret-scan step; a deliberate dummy value proves it fails, then is removed | **Done locally 17-12-2026**: `.github/scripts/secret-scan.sh` passes on the 485 tracked files; on dummy files outside the repository (in the scratchpad) it reported exactly 4 findings and exited 1, printing no values; a `.env.example`, a `${...}` placeholder and a short value were accepted. Runs in CI as `.github/workflows/secret-scan.yml`, not yet run on GitHub |
| BP-7 | Given a dependency with a known vulnerability, when the scan runs, then it is reported with its severity | ASSUMPTION (tool choice is the owner's) | scan run on `backend/pom.xml` and `frontend/package-lock.json` | Not run |
| BP-8 | Given the whole backend, when reviewed, then one report covers tenancy, IAM, audit, Business and Contacts, with severity, path and fix for each finding | CONFIRMED (Phase 0 checklist) | `upcraft-security-review` report in `docs/plans/` | Not run |
| BP-9 | Given an Admin invites an address that has no account, when a business is later provisioned for that address, then the platform adopts the INVITED account that has no membership instead of refusing; an address that has an ACTIVE account or any membership is still refused | ASSUMPTION (owner decision, section 7 question 3) | `ProvisioningServiceTest` and `InvitationFlowTest` additions | Not run |
| BP-10 | Given the docs, then the statuses, test counts, ADR-0014 and `architecture.md` match git and the code | CONFIRMED gap (G9) | review against `git log` and the test reports | **Done 17-12-2026** by reading each claim against `git log` and the 199-test run (docs only; no test exists for this) |
| BP-11 | Given `docs/11-bulk-mail.md`, then it covers the points in AC-17 and lists open questions; Gmail limits are taken from current Google documentation, not memory | CONFIRMED (AC-17) | owner review (no test) | Not run |
| BP-12 | Given 5,000 businesses and 20,000 contacts in a throwaway test database, when listing and searching, then the measured times and plans are recorded and a trigram index is added only if the numbers ask for it | ASSUMPTION (optional) | tagged `perf` test, not part of the default run | Not run |

## 6. Options Considered
| Decision | Option | Choice |
|---|---|---|
| BP-2 how Contact may use Business | A: keep `BusinessReferenceService` and `BusinessDependents` where they are and expose that package as a named interface. B: move the two interfaces to the module root package `com.upcraft.crm.business`. | **B**, if `verify()` flags them. Root-package types are public API by Modulith's default, so no annotation is needed. A would also expose `BusinessService`. Decide after the first `verify()` output. |
| BP-6 secret scan | A: a short shell step using `git ls-files` and patterns (no third-party action). B: a third-party scanner action. | **A** to start: no new dependency, and the repo is small. B needs approval. |
| BP-7 dependency scan | A: Dependabot config only (no code, alerts on GitHub). B: OWASP dependency-check in CI. | **A**, because it is a config file and needs no extra tool in the build. Owner decides. |
| BP-9 email squatting | A: adopt an INVITED account that has no membership when a business is provisioned for that address. B: leave as a known limit and add an operator command to clear it. | **A** (it was the fix proposed in the review). B is acceptable if the owner does not want provisioning behaviour to change. |

## 7. Questions for the owner (default in brackets)
1. **Scope.** ANSWERED 17-12-2026: yes, "pending backend" is the carry-over in this plan; Inquiry (master lists plus outbox) is planned separately afterwards.
2. **BP-3 and BP-12.** ANSWERED 17-12-2026 (default): later. Do BP-1, 2, 4, 5, 6, 10 first; BP-3 and BP-12 only if the owner asks.
3. **BP-9.** ANSWERED 17-12-2026 (default): option A, adopt the unused INVITED account that has no membership.
4. **BP-6 and BP-7.** ANSWERED 17-12-2026 (default): a plain shell secret scan and a Dependabot config, no third-party scanner.
5. **ADR-0014.** ANSWERED 17-12-2026 (default): mark it Accepted (done in BP-10).

## 8. Architecture and Data Flow
No new endpoint and no change to any existing endpoint, except BP-9, which changes one provisioning decision. BP-2 changes only where two interfaces live (if option B) and adds `package-info.java` files. BP-4 to BP-7 add files under `.github/`.

## 9. Affected Code
| # | File | Change | Item |
|---|---|---|---|
| 1 | `backend/src/test/java/com/upcraft/crm/ModularityTest.java` | New | BP-2 |
| 2 | `backend/src/main/java/com/upcraft/crm/business/service/BusinessReferenceService.java`, `BusinessDependents.java`, their users in `contact/` | Move to the module root only if `verify()` flags them (option B) | BP-2 |
| 3 | `backend/src/main/java/com/upcraft/crm/**/package-info.java` | New, only where `verify()` needs an explicit allowed dependency | BP-2 |
| 4 | `backend/src/test/java/com/upcraft/crm/ArchitectureRulesTest.java` | New, optional | BP-3 |
| 5 | `.github/workflows/backend.yml` | New: `mvn test` on Docker, OpenAPI drift step; actions pinned by commit | BP-4, 5 |
| 5a | `.github/workflows/secret-scan.yml`, `.github/scripts/secret-scan.sh` | New (deviation from the first plan, which put the scan in `backend.yml`): a separate workflow with no path filter, so a pull request that touches only the frontend or the docs is scanned too | BP-6 |
| 6 | `.github/workflows/frontend.yml` | Modified: `actions/checkout` and `actions/setup-node` pinned by commit (v4.4.0 for both) | BP-4 |
| 7 | `.github/dependabot.yml` | New, optional | BP-7 |
| 8 | `ProvisioningServiceImpl`, `InvitationServiceImpl`, their repositories and tests | Modify, only after question 3 | BP-9 |
| 9 | `docs/plans/*`, `docs/decisions/ADR-0011`, `ADR-0014`, `docs/modules/business-and-contacts.md`, `docs/architecture.md`, `AGENTS.md` status line | Update statuses and counts | BP-10 |
| 10 | `docs/11-bulk-mail.md` | New | BP-11 |
| 11 | `backend/src/test/java/com/upcraft/crm/business/ListSearchPerformanceTest.java` | New, optional, tagged `perf` | BP-12 |

## 10. API Contracts and Database Design
No contract change. BP-9 may add one forward-only migration `V8__...sql` if the adoption rule needs a database function or index; it is written as a file for the owner to apply through Flyway, never run by hand. If BP-12 recommends it, a trigram index on `business.name` and `contact.full_name` and `contact.email` would also be a `V8` or `V9` migration.

## 11. Performance and Regression Matrix
| Changed item | Dependent | Potential failure | Risk | Guard |
|---|---|---|---|---|
| Module test (BP-2) | Every module | Boundary rule too loose or too strict | Medium | negative control test; every exception has a reason |
| Interface move (BP-2 option B) | `ContactServiceImpl`, `ContactBusinessDependents`, Spring wiring | Bean not found at start-up | Low | `BusinessContactIsolationTest`, `ContactEndpointsTest` stay green |
| CI (BP-4 to BP-6) | All backend pull requests | Slow or flaky | Medium | watch the first runs; no retries |
| Provisioning rule (BP-9) | Login, invitations, provisioning | An existing account is adopted by mistake | High | tests for ACTIVE account, account with a membership, and INVITED without membership |
| Migration (BP-9, BP-12) | All tenant tables | RLS or role grants missing on a new object | High | `RlsCatalogGuardTest`, `SecurityDefinerGuardTest`, `RuntimeRoleIsolationTest` |

## 12. Rollout and Rollback
Order: BP-1, BP-2, BP-10 (docs that depend on BP-1 and BP-2), BP-4 to BP-6, BP-8, then the decision items BP-9, BP-7, BP-11, then the optional BP-3 and BP-12. Each step is its own commit; each commit needs the owner's approval of the exact commands. Rollback is a revert of that commit.

## 13. Implementation Checklist
- [x] 0. Read the Java rule files listed in section 2; `git status`; confirm baseline from section 1.3 (done 17-12-2026; baseline 196 tests, 0 failures)
- [x] 1. BP-2: run `ApplicationModules.verify()` once, record every violation (done 17-12-2026, see "First verify() result" below); the A/B decision per violation is waiting for the owner
- [x] 2. BP-2: write `ModularityTest` and the negative control; make it pass without blanket exceptions (done 17-12-2026: owner chose "Apply design"; option A with type-level `@NamedInterface("api")` on 13 types, `common` and `platform` as OPEN modules, `allowedDependencies` per module. Two negative controls run on a fixture app in `src/test/java/com/fixture/modularity` and use `detectViolations()`, because `verify()` on a cached instance can skip a second check. Full suite: 199 tests, 0 failures, BUILD SUCCESS. Not yet committed. Follow-up in BP-10: record the rule as an ADR-0001 amendment or `ADR-0015-module-boundaries.md`, because named interfaces differ from ADR-0001's default.)
- [x] 3. BP-10: reconcile the docs listed in G9 (done 17-12-2026, not yet committed). Written: `ADR-0015-module-boundaries.md`. Changed: ADR-0001 (pointer to ADR-0015), ADR-0011 and ADR-0014 status lines (ADR-0014 now Accepted, per "Approve defaults"), the status and checklist lines of the provisioning, access-matrix and users-invitations plans (each now names its commit: `b807a51`, `af4f90d` and `ad94d10`, `ad1aa19`), the Phase 0 plan (AC-11 to AC-13 point to `AuthFlowTest` and show PASSED; AC-15 shows PASSED; checklist), the module page, the Business and Contacts plan status, `docs/architecture.md`, the project `AGENTS.md` status line and one sentence of the frontend completion plan. Left as they were on purpose: AC-14, AC-16 and AC-17 (open until BP-5, BP-6 and BP-11), the "Not run" cells of old regression tables (history, not claims about now), and the unfinished security review of tenancy and IAM (BP-8). Branch note for the pull request: it is now 7 commits ahead of `origin/feat/development` (`6162973`, `41fbd28`, `f605e8d`, `9018d3f`, `abe7360`, `8eafe35`, `6437fbb`); the earlier count of 6 was before the module test commit.
- [x] 4. BP-4, BP-5, BP-6: backend workflow, OpenAPI drift step, secret scan; pin the frontend workflow's actions (written and checked locally 17-12-2026, not committed, **not yet run on GitHub**). Pinned commits, read from GitHub's API by the page-reading agent on 17-12-2026 and not checked a second way: `actions/checkout` v4.4.0 `11d5960a…7262`, `actions/setup-java` v4.9.1 `cf277c60…f6c3`, `actions/setup-node` v4.4.0 `49933ea5…0020`, `actions/upload-artifact` v4.6.2 `ea165f8d…fa02`. Known: `setup-java` v4 prints a deprecation warning (a newer major exists); the frontend workflow already used v4, so no major was changed here. Risks to watch in the first run: Docker Hub pull limits for `postgres:16-alpine` on a shared runner, a test that needs an environment variable that exists only locally, and any ordering difference in the generated OpenAPI file.
- [ ] 5. BP-8: security review of the whole backend; findings recorded, fixes planned separately
- [ ] 6. BP-9: only after question 3
- [ ] 7. BP-7: Dependabot config only after question 4
- [ ] 8. BP-11: bulk-mail design doc (needs web research for the Gmail limits)
- [ ] 9. BP-3 and BP-12 only after question 2
- [ ] 10. Definition-of-done report: `mvn test` result, what was not run, remaining risks

### First verify() result (17-12-2026, `ModularityTest` first version, no annotations yet)
- Seven top-level packages are treated as modules: `audit`, `business`, `common`, `contact`, `iam`, `notification`, `platform`. The test fails, as expected, with 62 distinct "depends on non-exposed type" violations. There is **no dependency cycle** and no other kind of violation.
- Cause: the code uses layered sub-packages inside each module (`service`, `dto`, `enums`, ...), and Modulith treats only the module's root package as its public API.
- Violations by group:
  1. **Shared kernel** (`common`, `platform.tenancy`) used by every module: DTOs, entities, enums, exceptions, utilities, validation, `ProblemResponseWriter`, `TenantContextHolder`, `TenantScope`.
  2. **audit** used by `business`, `contact`, `iam`: `AuditAction`, `AuditEntityType`, `AuditLogService`.
  3. **iam** used by `business`, `contact`: `AccessLevel`, `PageCode`, `RequiresAccess`, `AuthenticatedUser`, `CurrentUserResolver`.
  4. **notification** used by `iam`: `InvitationEmail`, `InvitationEmailSender`.
  5. **business** used by `contact`: `BusinessDependents`, `BusinessReferenceService` and its nested `BusinessReference`.
- The `@NamedInterface` annotation in Modulith 2.2.0 can sit on a single type or on a package (checked in the library jar), and `@ApplicationModule(type = OPEN)` exists.
- Proposed design (recommended; waiting for the owner): `@ApplicationModule(type = OPEN)` in a `package-info.java` for `common` and `platform` (shared kernel); `@NamedInterface` on exactly the 13 types listed in groups 2 to 5 (one import and one annotation line each, no code moved); optionally an `allowedDependencies` list per module that fixes today's direction: `audit` to `common`; `business` to `audit`, `iam`, `common`; `contact` to `business`, `audit`, `iam`, `common`; `iam` to `audit`, `notification`, `platform`, `common`. Rejected: package-level named interfaces (they would also expose internals such as `iam.security.TenantContextFilter`), and moving the types to the module roots (a much larger diff).
- `ModularityTest.java` exists in the working tree and **fails until that design is applied**; it must not be committed in this state.

## 14. Owner-held and carried forward (not in this plan)
- Owner runs: the frontend smoke test against the real backend; one real invitation email with real SMTP settings (G8); the manual screen-reader pass.
- Carried to the Inquiry plan: ADR-0008's "not yet verified" items (JobRunr with PostgreSQL storage, nested transactions with a different tenant, performance with several tenants at once); the master-lists engine decision for query types; the transactional outbox; `emailUnsubscribed` enforcement.
- Opening the pull request for the six commits (browser, because `gh` is missing).

## 15. Not verified by the review behind this plan
I did not read every plan and ADR line by line; the gap list comes from status lines, unchecked boxes, searches and the files named above. I expect, but have not yet shown, that Modulith's `verify()` flags the Contact-to-Business imports. I did not measure performance, scan dependencies, test SMTP, or review the code for new security findings in this pass.
