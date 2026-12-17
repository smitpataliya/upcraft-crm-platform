# Upcraft CRM Platform - IAM access matrix (roles, page access, enforcement) Plan

## Task Level: T3 (authorization, tenant isolation, new privileged data)
## Status: Built and tested on 16-12-2026 (116 tests pass). Security review done (section 14) and committed in `af4f90d` and `ad94d10` (16-12-2026). Owner approved the plan and ADR-0012 with "Approve, build it".

## 1. Confirmed Understanding
- Business goal: the buyer's Admin creates roles and sets Read / Write per page; every endpoint refuses a caller who lacks the right; the front end can ask what the caller may do (doc 10).
- In scope: the page registry, the per-role matrix, the access check on every endpoint (`@RequiresAccess`), `GET /me/access`, `GET /pages`, role endpoints (list, create, clone, rename, edit matrix, delete when unused), the append-only audit log, tests that prove it.
- Out of scope: the Users screen and its endpoints (invite, change role, disable, resend, revoke, last-admin guard), one-click Manager / User starters at onboarding (needs the front end), own-records-only data scope, field-level permissions, API-key scopes, the CRM pages themselves.

## 2. Owner decisions (answered 16-12-2026: D1 with the Users step, D2 within 15 seconds, D3 only Admin, D4 build the audit log now)
| ID | Question | Decision | Why it matters |
|---|---|---|---|
| D1 | Where does the last-admin guard (rule 3) go? | With the Users step. This step builds no way to change a membership, so a guard here would have no caller | The guard needs a path that demotes or disables a member |
| D2 | How fast must a changed matrix take effect? | Within 15 seconds (same short cache as the session check, cleared at once on the instance that made the change) | Doc 10 rule 10 says "next request"; exact next-request costs one extra small query on every request |
| D3 | Doc 10 contradicted itself on who edits matrices | Only the system ADMIN role manages roles, users and keys in release 1; admin-only pages can never be granted to others | A role that can edit matrices can give itself every right |
| D4 | Audit log now or in Hardening? | Build a small append-only `audit_log` now and wire provisioning, accept-invitation and every role change into it | Role and matrix changes are the most security-relevant writes in the product |

## 3. Assumptions and constraints
| Item | Class | Detail |
|---|---|---|
| One role per user per business | CONFIRMED (doc 10 section 8) | Already modelled: `tenant_membership.role_id` |
| ADMIN has no matrix rows; the check short-circuits for the system role | ASSUMPTION (built so) | Gives "Admin has every page, including future ones" with nothing to keep in sync |
| The page registry holds every non-parked page of doc 10 section 3.1 now, even if its screen is not built | ASSUMPTION (built so) | One migration instead of one per page. Cells for unbuilt pages do nothing until the page exists |
| Pages are defined twice: a Java enum and the `page` table. A test fails if they differ | ASSUMPTION (built so) | New page = enum value + migration row |
| No new library | CONFIRMED | A small bounded in-house cache like `SessionValidityCache` |
| `GET /me/access` is open to any signed-in member of a business | ASSUMPTION (built so) | It only describes the caller's own rights |
| A no-access page answers 403 `ACCESS_DENIED` (doc 10 rule 7), not 404 | CONFIRMED | Doc 05 |

## 4. Pre-mortem and risks
- Weakest link: forgetting the annotation on a future endpoint leaves it open to every member. Mitigation built: the application refuses to start if any of our web endpoints has none of `@RequiresAccess`, `@AnyAuthenticated`, `@PublicEndpoint`. It already caught one unmarked test controller during this build.
- Failure mode 1: a stale matrix after an edit. Mitigation built: a change on this server forgets the whole business's cached rights after commit; another instance sees it after at most the cache lifetime (15 s default).
- Failure mode 2: two admins edit one matrix at once and the second silently overwrites the first. Mitigation built: the request carries the role's `version`; a mismatch answers 409 `ROLE_VERSION_CONFLICT`.
- Failure mode 3: a cached matrix leaks across businesses. Mitigation built: the cache key holds business and user; the rights are read inside a tenant-bound transaction under Row-Level Security.
- Failure mode 4: admin-only pages granted to a normal role through a crafted request or a future code path. Mitigation built: refused in the service and by a database trigger.

## 5. ADR
`docs/decisions/ADR-0012-access-matrix.md` (Accepted).

## 6. Acceptance criteria and results
Numbers follow the tests as built (the planning numbers A-1 to A-13 were regrouped; every planned criterion is covered).

| ID | Criterion (Given / When / Then) | Verified by (test) | Result |
|---|---|---|---|
| A-1 | The page list in code and the `page` table are identical (code, group, name, description, order, admin-only); only Users, Roles and access, API keys are admin-only | `PageRegistryGuardTest` (2 tests) | Pass |
| A-2 | A role with no row, read only, or read and write is judged correctly for a read and a write endpoint; a right on another page does not help; 403 is problem+json with `ACCESS_DENIED` and a trace id | `AccessEnforcementTest` (none / read / read+write / other page) | Pass |
| A-3 | The Admin role passes everywhere with no matrix row | `AccessEnforcementTest.endpoint_whenMemberIsAdmin...` | Pass |
| A-4 | A changed matrix applies to the next request (cache off in the integration tests); the cache lifetime bound, expiry and forget-business are proven on the cache itself | `AccessEnforcementTest.endpoint_whenMatrixRowChanges...`, `CallerAccessCacheTest` (5 tests) | Pass (multi-instance staleness not run end to end, see section 13) |
| A-5 | Two businesses with the same role name never share rights; a role id of another business answers 404 on read, delete, matrix save and clone | `AccessEnforcementTest.endpoint_whenAnotherBusinessHasTheSameRoleName...`, `RoleEndpointsTest.roleEndpoints_whenRoleBelongsToAnotherBusiness...`, `RlsCatalogGuardTest` (new tables) | Pass |
| A-6 | Role endpoints, `GET /pages` need the admin-only page: a member with other pages is refused and nothing is created; the Admin lists roles and pages | `RoleEndpointsTest` (list, not-admin, pages) | Pass |
| A-7 | Create: empty matrix, trimmed name, audited; name unique ignoring case (including "admin"); blank and 101-character names 400; limit of 50 roles gives 409 `ROLE_LIMIT_REACHED` | `RoleEndpointsTest.createRole_*` | Pass |
| A-8 | Saving a matrix stores it, bumps the version and access version, takes effect for the member's next request, is audited page by page (before / after), is a full replace and never deletes a row | `RoleEndpointsTest.updateAccess_*` | Pass |
| A-9 | Write without read, unknown page, repeated page, and admin-only pages give 400 (`INVALID_ACCESS_MATRIX` / `PAGE_NOT_GRANTABLE`) and store and audit nothing; the same rules hold in the database from plain SQL | `RoleEndpointsTest.updateAccess_whenMatrixInvalid...`, `AccessMatrixSchemaTest` (9 tests) | Pass |
| A-10 | Two edits from the same starting version: the second gets 409 `ROLE_VERSION_CONFLICT` for matrix and rename, and stores nothing | `RoleEndpointsTest.updateAccess_whenSavedFromAnOutdatedVersion...` | Pass |
| A-11 | Rename keeps the matrix, refuses a taken name, is audited; the ADMIN role cannot be renamed, edited or deleted (409 `SYSTEM_ROLE_READ_ONLY`) and always shows every page | `RoleEndpointsTest.updateRole_*`, `systemRole_*` | Pass |
| A-12 | A role held by any membership, including a disabled one, cannot be deleted (409 `ROLE_IN_USE`); an unused role is soft deleted, is then 404, its name is free again, audited | `RoleEndpointsTest.deleteRole_*` | Pass |
| A-13 | Clone copies the matrix to a new role; cloning Admin gives every page except the three admin-only ones; both audited | `RoleEndpointsTest.cloneRole_*` | Pass |
| A-14 | `GET /me/access` shows role and rights for a member and every page for the Admin; never cached; 401 without a token | `RoleEndpointsTest.myAccess_*` | Pass |
| A-15 | The runtime role can add and read audit rows but never update, delete or truncate them; it cannot edit the page registry, delete matrix rows, move a role to another business or promote it to system | `AccessMatrixSchemaTest.runtimeRole_*` | Pass |
| A-16 | An endpoint without a marker stops the application starting; a negative control proves the guard reports an unmarked endpoint and not the marked ones | `EndpointAccessGuardTest` (2 tests) | Pass |
| A-17 | Provisioning, re-invite and accepting an invitation write audit rows | Wired in `ProvisioningServiceImpl` and `InvitationServiceImpl`; the existing provisioning and invitation tests still pass. No test reads those three rows yet | Partly verified (see section 13) |

Full run: `mvn test` in `backend`, **115 tests, 0 failures, 0 errors** (70 before this step, 45 new), BUILD SUCCESS, 16-12-2026. Surefire reports were scanned for token-like text, the test password and bearer headers: none found.

## 7. Options considered (how the check is wired)
| Option | How | Pros | Cons | Decision |
|---|---|---|---|---|
| A | `@PreAuthorize("@access.has('LEADS','WRITE')")` strings | No new classes | A typo in a string is found only at runtime | Rejected |
| B | Own `@RequiresAccess(page = PageCode.LEADS, level = WRITE)`, a meta-annotation of `@PreAuthorize("@accessGuard.isAllowed('{page}', '{level}')")` using Spring Security annotation templates, plus the startup check | Typed, one component, works for any later non-HTTP caller | Controllers become proxied | **Selected, built** |
| C | Servlet `HandlerInterceptor` reading the annotation | No proxies | HTTP only | Rejected |

Cache: per (business, user), bounded, no new library. (The plan said per role and access version; per member is simpler and cannot mix two members' answers. The role's `access_version` is stored in each entry for later use.)

## 8. Design (as built)
- Request flow: token verified, session check (existing), tenant bound, then the method-security interceptor calls `AccessGuard`, which asks `CallerAccessProvider` (cache, else one read-only tenant-bound transaction: active membership role, role, matrix rows). System role: allow. Unknown, deleted or missing role: deny and log without personal data.
- Registry: `page` table, global, runtime role has SELECT only. Matrix: `role_page_access` with Row-Level Security, composite foreign key to `role`, CHECK write implies read, trigger refusing admin-only pages for non-system roles. No rows for ADMIN.
- Role writes: column-limited UPDATE on `role` and `role_page_access`; no DELETE anywhere (soft delete).
- Audit: `audit_log` (append-only; INSERT and SELECT only for the runtime role; row-level security). Changes are stored as a small JSON object with ids, names and NONE / READ / WRITE levels, never passwords, tokens or email addresses.
- Endpoints (all `/api/v1`): `GET /me/access`, `GET /pages`, `GET/POST /roles`, `GET/PATCH/DELETE /roles/{id}`, `PUT /roles/{id}/access`, `POST /roles/{id}/clone`.
- Errors: 403 `ACCESS_DENIED`, 404 `RESOURCE_NOT_FOUND`, 409 `ROLE_IN_USE`, `ROLE_VERSION_CONFLICT`, `ROLE_NAME_TAKEN`, `SYSTEM_ROLE_READ_ONLY`, `ROLE_LIMIT_REACHED`, 400 `PAGE_NOT_GRANTABLE`, `INVALID_ACCESS_MATRIX`, `VALIDATION_FAILED`.

## 9. Affected code (built)
- Migration `V5__page_access_matrix_and_audit_log.sql`.
- `iam.access`: `RequiresAccess`, `AnyAuthenticated`, `PublicEndpoint`, `PageCode`, `PageGroup`, `AccessLevel`, `PagePermission`, `CallerAccess`, `CallerAccessCache`, `CallerAccessProvider`, `AccessGuard`, `EndpointAccessGuard`; `iam.config.AccessConfig`.
- `iam.entity.RolePageAccessEntity`, `RolePageAccessRepository`, `RoleMemberCountProjection`; additions to `RoleRepository`, `TenantMembershipRepository`.
- `RoleService` / `RoleServiceImpl`, `AccessService` / `AccessServiceImpl`, `RoleController`, `AccessPageController`, `MeController` (`/me/access`), request and response DTOs.
- `audit`: `AuditAction`, `AuditEntityType`, `AuditLogService` / `AuditLogServiceImpl`, `AuditLogRepository`; wired into `ProvisioningServiceImpl` and `InvitationServiceImpl`.
- `GlobalExceptionHandler` (409, 404 and access-denied handlers), `NotFoundException`, `ErrorCode` additions, `CrmSecurityProperties` (access cache lifetime and size, maximum roles).
- Existing controllers got explicit markers (`AuthController` login, refresh, logout and `InvitationController` public; `MeController`, select-tenant any signed-in member).
- Tests: see section 6; `TenantProbeController` (test only) got two Leads endpoints and a class marker; `TestSecurityProperties` got the access cache lifetime.

## 10. Regression matrix
| Changed item | Dependent | Potential failure | Risk | Test | Result |
|---|---|---|---|---|---|
| Method security enabled | every controller | An unmarked endpoint stops the application | Medium | `EndpointAccessGuardTest`, `AuthFlowTest`, `InvitationFlowTest` | Pass (the guard did stop the context once for the unmarked test controller; fixed) |
| `role` and matrix UPDATE grants | provisioning | Wider grant than needed | Low | `AccessMatrixSchemaTest.runtimeRole_*` | Pass |
| Access denied now 403 | error contract | Wrong body shape | Low | `AccessEnforcementTest` checks problem+json | Pass |
| New tenant tables | Row-Level Security guard | Table without policy | Low | `RlsCatalogGuardTest` | Pass |
| Audit calls inside provisioning and acceptance | provisioning, invitation flows | A failing audit insert rolls back the business | Medium | `ProvisioningServiceTest`, `ProvisioningCommandTest`, `InvitationFlowTest` | Pass |

## 11. Rollout and rollback
Forward-only migration V5; no data change to existing rows. Rolling back the application version leaves the new tables unused. Releasing without the startup check would be unsafe; the check is part of the step.

## 12. Implementation checklist
- [x] Owner answers D1 to D4 and approves this plan and ADR-0012
- [x] Baseline `mvn test` (70 tests)
- [x] V5 migration, entities, repositories
- [x] Access annotation, guard, cache, startup check, `GET /me/access`, `GET /pages`
- [x] Role service and endpoints
- [x] Audit log
- [x] Tests, full `mvn test` (115 pass)
- [x] `upcraft-security-review` of this step (section 14: 0 High, 0 Medium, 4 Low; finding 3 fixed, 1 and 4 accepted, 2 belongs to the Users step)
- [x] Commit approval (exact commands shown first): committed in `af4f90d` and `ad94d10` (16-12-2026)

## 13. Not verified yet / known limits
- Method security runs after the request body is read and validated, so an unauthorized caller who also sends an invalid body may get 400 instead of 403. No data is exposed; the fix is a pre-check in the filter chain, not built.
- Matrix cells for pages whose screens are not built do nothing yet.
- Staleness across several server instances is bounded by the cache lifetime (15 s default) only in theory: no multi-instance test exists, and the integration tests run with the cache off. The cache's expiry, per-member key and forget-business are unit tested.
- Audit rows for provisioning, re-invite and invitation acceptance are written by code that the existing tests execute, but no test reads those rows back. Role create, clone, rename, matrix change and delete audit rows are read back.
- The audit log has no read endpoint yet (page AUDIT_LOG exists in the registry).
- The per-role limit of 50 is counted without a lock: two simultaneous creations at 49 roles could reach 51. Harmless; noted.
- Open from earlier steps and unchanged: client address behind a proxy, in-memory login limiter counters, no dependency scan, provisioning command not run from a real jar, column-level grants on `tenant_membership` and `app_user` still broad, the last-admin guard (Users step).
- No performance or load measurement was made. Each request that is not served from the cache costs one extra small read-only transaction.
- A real simultaneous double save (both pass the version check, the database version column decides) is handled in code (`ObjectOptimisticLockingFailureException` becomes 409) but only the sequential stale-version case is tested.

## 14. Security review of this step (upcraft-security-review, 16-12-2026)
Method: read the access guard, provider, cache, role service, audit code, controllers, migration V5 and the tests. Not done: automated scanner, dependency scan, load or abuse test, review of the front end (none exists).

Result: **0 High, 0 Medium, 4 Low.** Checked and found sound: default-deny stays (`anyRequest().authenticated()`); every endpoint is marked and the start-up check refuses an unmarked one; a role id of another business is 404 (Row-Level Security) on every role endpoint; requests use DTOs only (no entity binding); all SQL is parameterized (the one native insert uses bound parameters); audit rows hold ids, page codes and levels, no password, token or email; the runtime role cannot change or delete audit rows, delete roles or matrix rows, promote a role to system or move it to another business; a database trigger and CHECK back the application rules.

| # | Severity | Finding | Proof / path | Suggested fix |
|---|---|---|---|---|
| 1 | Low | A rights read that started just before a matrix commit can be cached right after this server forgot the business, so the old rights live up to the cache lifetime (15 s) | Request reads the old matrix, admin commits and forgets the business, request stores its old answer | Accepted by D2 (same bound). A version stamp on the cache entry would close it; not worth the code now |
| 2 | Low | Disabling or demoting a member (Users step) must also forget that business's cached rights, or the member keeps access up to 15 s | `CallerAccessCache` is only cleared by role and matrix changes today | Make `forgetBusiness` part of the Users step and add its test |
| 3 | Low | `@PublicEndpoint` is a marker only; the path must also be in the permit list of `SecurityConfig`. A marked path missing there stays authenticated (safe). A path in the permit list without the marker is not caught | Mismatch between the two lists | **Fixed 16-12-2026:** `SecurityConfig.PUBLIC_POST_PATHS` is now the single list used by the filter chain, and `EndpointAccessGuardTest.publicPaths_whenComparedWithPublicEndpointMethods_areTheSameSet` fails if it and the `@PublicEndpoint` POST methods differ in either direction. Full run: 116 tests pass |
| 4 | Low | Unauthorized caller with an invalid body can see 400 instead of 403 (method security runs after validation) | Known limit, section 13 | A pre-check in the filter chain, later if the contract needs it |

Open for the Users step (not defects here): last-admin guard (D1), forgetting cached rights on membership change (finding 2), audit entries for member invite, role change and disable.
