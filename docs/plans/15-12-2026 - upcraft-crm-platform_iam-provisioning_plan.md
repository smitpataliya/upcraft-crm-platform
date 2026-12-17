# Upcraft CRM Platform - IAM provisioning (create a business and its Admin) Plan

## Task Level: T3 (creates tenants and accounts, issues credentials, adds a privileged database path)
## Status: Built and tested 15-12-2026 (owner approved the plan and ADR-0011 the same day); security-reviewed 15-12-2026 (section 15) and the fixes made 16-12-2026 (70 tests then); committed in `b807a51`. 61 tests passed when built (42 before this step); the whole backend suite is 199 tests on 17-12-2026.

Parent plans: `14-12-2026 - upcraft-crm-platform_phase0-foundations_plan.md`, `15-12-2026 - upcraft-crm-platform_iam-login_plan.md`. Design sources: `docs/10-roles-and-access.md` (rules 1 to 3, section 7), ADR-0006, ADR-0008, ADR-0009. Decision record: `docs/decisions/ADR-0011-business-provisioning.md`.

## 1. Confirmed Understanding
- Business goal: a sold business can be created and its buyer can sign in as that business's Admin. Today no account can be created through the product (tests insert rows by hand), so nothing can be sold or demonstrated, and the first business (Upcraft's own, for support tickets and inquiries) cannot exist.
- In scope:
  1. A command-line provisioning step: business name, optional slug, buyer name and email in; business, system ADMIN role, buyer account (INVITED), membership and a single-use invitation out, in one transaction. The invitation link is printed once to the operator.
  2. Public endpoint `POST /api/v1/auth/accept-invitation`: the buyer sets a password; account and membership become ACTIVE; the buyer then signs in with the existing login.
  3. The `role` table with the system ADMIN role per business, `role_id` and `membership_status` on `tenant_membership`.
- Out of scope (non-goals): sending the invitation email (outbox and sender accounts are phase 2), the HTTP endpoint `POST /admin/v1/tenants` and platform-operator accounts, adding an existing account to a second business, the page registry, the read/write matrix, `@RequiresAccess` and the last-admin guard (next step), resend or revoke invitation endpoints and the Users screen, the `audit_log` table, self-serve sign-up, password reset, seeding masters, pipelines and templates (those modules do not exist yet).

## 2. Assumptions & Constraints
| Item | Classification | Detail |
|---|---|---|
| Entry point is a command run on the server by the owner, not an HTTP endpoint | CONFIRMED (owner, 15-12-2026) | Deviates from doc 05 (`POST /admin/v1/tenants`) until a platform console exists. The same `ProvisioningService` gets the HTTP endpoint later. |
| Invitation link is shown once to the operator, who delivers it | CONFIRMED (owner) | Email delivery plugs in later through the outbox without changing the invitation. |
| Buyer email that already has an account is refused | CONFIRMED (owner) | Handled with the Users and invite-member step. A person who owns two businesses cannot be provisioned twice until then. |
| Roles in this step: table and ADMIN role only | CONFIRMED (owner) | ADMIN needs no matrix rows (doc 10 rule 2). |
| No database holds data yet, so `role_id` can be NOT NULL | ASSUMPTION | The local Docker database was never started and nothing is deployed. If a database with memberships exists, V4 must backfill first. |
| Invitation valid 7 days; password 12 to 128 characters, no composition rules | ASSUMPTION | NIST 800-63B style. A breached-password check needs a new library and is not included. |
| After accepting, the buyer signs in with the normal login (no automatic session) | ASSUMPTION | Smaller surface; one extra step for the buyer. |
| The accept page lives in the future frontend; the link uses a URL fragment (`...#token=...`) | ASSUMPTION | A fragment is never sent to servers or written to access logs. The base URL comes from configuration. |
| No new dependency | CONFIRMED | Everything uses libraries already approved. |

## 3. Pre-Mortem & Material Risks
- Weakest link: the invitation token. Whoever holds the link becomes the business Admin. Mitigations: 256-bit random, only the SHA-256 hash stored, 7-day expiry, single use decided by one UPDATE, generic error for unknown, expired, used and revoked tokens, per-address failure limit. It still travels through whatever channel the operator uses (chat, mail); the operator must send it privately and tell the buyer to accept promptly.
- Production failure modes (6 months on):
  1. A business exists with no usable Admin (link lost, expired): there is no resend yet. Mitigation: provisioning can be re-run only after the unused business is removed by hand; the Users step adds resend. Documented in the operator notes.
  2. The privileged create function is abused after an application compromise. It can only insert one tenant and one unusable (no password) INVITED account; it cannot read or change any other row. Mitigation: fixed allow-list, pinned search_path, guard test, and the invitation still needs the operator's link.
  3. Login code that treats every membership as active lets an INVITED user in. Mitigation: `find_active_memberships` requires `membership_status = 'ACTIVE'` (V4), with a test.
- Partial failure (tenant created, role or invitation missing): everything runs in one transaction; a test forces a failure after the tenant insert and checks no row is left.

## 4. Architecture Decision Record
`docs/decisions/ADR-0011-business-provisioning.md` (written with this plan, status Proposed until you approve).

## 5. Acceptance Criteria
| ID | Criterion (Given / When / Then) | Basis | Verified by (test) | Result |
|---|---|---|---|---|
| P-1 | Given a name and a new buyer email, when provisioning runs, then one business, one system ADMIN role, one INVITED account without a password, one INVITED membership linked to that role and one unused invitation exist, and the invitation stores only a hash | CONFIRMED (doc 10 rule 1) | `ProvisioningServiceTest.provision_whenNewBuyer_createsEverythingInOneStep` | PASSED 15-12-2026 |
| P-2 | Given an email that already has an account, when provisioning runs, then it is refused and no business, role or invitation row is left | CONFIRMED (owner) | `ProvisioningServiceTest.provision_whenEmailExists_refusesAndLeavesNothing` (also `provision_whenSlugTaken_refusesAndCreatesNoAccount`) | PASSED 15-12-2026 |
| P-3 | Given a failure after the business row is written, when provisioning runs, then the whole transaction rolls back | ASSUMPTION | `ProvisioningServiceTest.provision_whenLaterStepFails_rollsBackTheBusiness` (a temporary database trigger makes the invitation insert fail after the business, account, role and membership were written) | PASSED 15-12-2026 |
| P-4 | Given a valid link, when the buyer accepts with a good password, then the account and membership become ACTIVE, and login then returns the new business (Admin) | CONFIRMED | `InvitationFlowTest.accept_whenTokenValid_activatesAndLoginWorks` (also `accept_whenStaleBearerTokenSent_stillWorks`) | PASSED 15-12-2026 |
| P-5 | Given a used, expired, revoked or unknown token, when accept is called, then the answer is the same generic 400 and nothing changes | CONFIRMED (security review style) | `InvitationFlowTest.accept_whenTokenNotUsable_isRefusedIdentically` | PASSED 15-12-2026 |
| P-6 | Given a password shorter than 12 characters, when accept is called, then 400 with field errors and the invitation stays usable | ASSUMPTION | `InvitationFlowTest.accept_whenPasswordWeak_keepsInvitationUsable` | PASSED 15-12-2026 |
| P-7 | Given two parallel accepts of one token, then exactly one succeeds | CONFIRMED (single-use) | `InvitationFlowTest.accept_whenTwoRequestsRace_exactlyOneWins` (the test pool has one database connection, so the two requests are partly serialized; the single-use UPDATE itself is not proven under true database concurrency) | PASSED 15-12-2026 |
| P-8 | Given an INVITED membership, when the buyer's account lists businesses or logs in, then it is not listed and cannot enter | CONFIRMED | `MembershipIsolationTest.findActiveMemberships_whenMembershipIsInvitedOrDisabled_listsNothing` and `InvitationFlowTest.login_whenMembershipStillInvited_isRefusedWithNoActiveBusiness` | PASSED 15-12-2026 |
| P-9 | Given the runtime role, then it cannot INSERT into `tenant` or `app_user` directly, and can create a business only through the provisioning function; every SECURITY DEFINER function still pins its search_path | CONFIRMED (ADR-0008) | `RuntimeRoleIsolationTest.runtimeRole_whenInsertingBusinessOrAccountDirectly_isRefused` (privilege check, not an attempted insert), `SecurityDefinerGuardTest` (count 2 to 4) | PASSED 15-12-2026 |
| P-10 | Given another business, then it cannot see this business's roles or invitations (RLS) | CONFIRMED | `RlsCatalogGuardTest` (new tables picked up) plus `ProvisioningServiceTest.roles_areInvisibleToOtherBusinesses` | PASSED 15-12-2026 |
| P-11 | Given the command with the provisioning profile, when it runs, then it creates the business, prints the link once to standard output, never writes the token to a log, starts no web server, and exits non-zero on failure | CONFIRMED (owner) | `ProvisioningCommandTest` (a second application is started in-process with the `provision` profile; output and logs captured; "no web server" = the context is not a web context; "non-zero exit" = start-up fails with the refusal code, the real process exit code was not run) | PASSED 15-12-2026 |
| P-12 | Given repeated bad tokens from one address, then that address gets 429 before more attempts | ASSUMPTION | `InvitationFlowTest.accept_whenAddressFailsRepeatedly_isThrottled` | PASSED 15-12-2026 |

## 6. Non-Functional Requirements
- Provisioning is an operator action, a few per day at most: no latency target. Accept is a public endpoint: p95 under 500 ms including one Argon2id hash (same class as login), body under 2 KB (existing size filter covers `/api/v1/auth/**`), hash slots and address limiter shared with login.
- No lists, so no paging; nothing cached; responses `Cache-Control: no-store`.
- Data retention: invitations kept after use (history), not purged in this step.

## 7. Options Considered & Trade-offs
Entry point (owner chose option 1, recorded for the evidence):
| Option | Pattern | Complexity | Pros | Cons / Risks | Decision |
|---|---|---|---|---|---|
| 1 | Command-line step on the server, same service code | Low | No new web endpoint or operator login to attack; fits one operator | Needs server access; deviates from doc 05 | SELECTED (owner) |
| 2 | HTTP `/admin/v1/tenants` with a platform-operator login | High (second identity system, MFA, audit) | No server access needed | Largest attack surface before any platform console exists | REJECTED for now |

How the privileged inserts happen (my recommendation, ADR-0011):
| Option | Pattern | Pros | Cons / Risks | Decision |
|---|---|---|---|---|
| A | Grant INSERT on `tenant` and `app_user` to the runtime role | Simplest | Any application bug or injection can create tenants and accounts; weakens ADR-0008 | REJECTED |
| B | One SECURITY DEFINER function `platform_create_business_and_buyer(...)` that inserts only those two rows; tenant-scoped rows are written by normal code under Row-Level Security | Runtime grants unchanged; one auditable allow-list; works unchanged when HTTP is added | Another privileged function to guard | SELECTED |
| C | A second database role and datasource used only by the command | Strongest: the web process can never create tenants | Second credential and datasource config for a one-operator tool | REJECTED for now (revisit when the platform console exists) |

Evidence that would change my mind: if the web process and the command are deployed separately anyway, option C becomes cheap and better.

## 8. Architecture & Data Flow
Provisioning (one transaction, bound to the new business id so Row-Level Security accepts the tenant-scoped inserts):
1. Command parses `--business-name`, `--buyer-full-name`, `--buyer-email` and optional `--slug`; validates them (same rules as the database checks).
2. `ProvisioningService.provision(...)` generates the business id, user id and token; opens a transaction under `TenantScope` of the new business id.
3. Calls `platform_create_business_and_buyer(tenant_id, name, slug, user_id, email, full_name)`: inserts `tenant` (TRIAL) and `app_user` (INVITED, no password); unique violations on slug or email become domain errors.
4. Inserts the ADMIN `role` (system), the INVITED `tenant_membership` (with `role_id`) and the `invitation` (token hash, 7-day expiry) through the normal JPA path.
5. Commit; the runner prints the link `<crm.invitation.accept-url>#token=<token>` once to standard output. The token exists only in memory and in that output.

Accept (public `POST /api/v1/auth/accept-invitation`, body `{token, password}`):
1. Address limiter check; hash the token; call `find_invitation_for_acceptance(token_hash)` (SECURITY DEFINER, returns tenant, membership and user ids only if unused, unrevoked and unexpired).
2. Generic 400 when nothing is returned (and count a failure for the address).
3. Hash the password outside any transaction (bounded gate), then one transaction under `TenantScope`: single-use UPDATE on the invitation (`accepted_at is null and revoked_at is null and expires_at > now`; one row means this caller won), set password hash and `ACTIVE` on the account, `ACTIVE` on the membership.
4. 204. The buyer signs in through the existing login. All changes are logged by id only.

Layers: `iam/controller` (accept endpoint), `iam/service` (`ProvisioningService`, `InvitationService`), `iam/repository`, `iam/entity`, `iam/provisioning/ProvisioningCommandRunner` (active only under profile `provision`, web application type none). Controllers contain no logic.

## 9. Affected Code (new unless marked Modified)
| # | File | Purpose |
|---|---|---|
| 1 | `db/migration/V4__roles_invitations_and_provisioning.sql` | `role` table (RLS), `invitation` table (RLS), `tenant_membership.role_id` and `membership_status`, grants, the two SECURITY DEFINER functions (pinned search_path), `find_active_memberships` replaced to require ACTIVE membership |
| 2 | `iam/entity/RoleEntity`, `InvitationEntity`; `TenantMembershipEntity` (Modified: `roleId`, `membershipStatus`); `iam/enums/MembershipStatus`, `iam/enums/SystemRole` | model |
| 3 | `iam/repository/RoleRepository`, `InvitationRepository`, `PlatformProvisioningRepository` (native function calls) | data access |
| 4 | `iam/service/ProvisioningService(+Impl)`, `InvitationService(+Impl)`; `iam/model/ProvisionedBusiness` (token never in `toString`) | logic |
| 5 | `iam/controller/InvitationController`; `iam/dto/request/AcceptInvitationRequestDTO` (token, password 12 to 128, `toString` masks both) | HTTP |
| 6 | `iam/provisioning/ProvisioningCommandRunner`, `ProvisioningProperties` | command |
| 7 | `common/util/TokenHasher` (SHA-256 hex), `common/enums/ErrorCode` (Modified: `INVALID_INVITATION`, `EMAIL_ALREADY_REGISTERED`, `SLUG_ALREADY_TAKEN`), `SecurityConfig` (Modified: permit the accept path, ignore Bearer there), `application.properties` (Modified: `crm.invitation.*`) | support |
| 8 | Tests: `ProvisioningServiceTest`, `InvitationFlowTest`, `ProvisioningCommandTest`; `AbstractTenancyIntegrationTest` (Modified: fixtures create the ADMIN role and an ACTIVE membership); `RuntimeRoleIsolationTest`, `SecurityDefinerGuardTest`, `MembershipIsolationTest` (Modified) | proof |
| 9 | `docs/10-roles-and-access.md` section 7 and `docs/05-api-design.md` (Modified: command-first note, accept endpoint) | docs |

## 10. API Contracts & Database Design
- `POST /api/v1/auth/accept-invitation` (public): request `{token, password}`; 204 on success; 400 `VALIDATION_FAILED` (password length); 400 `INVALID_INVITATION` (any unusable token, identical body); 429 `TOO_MANY_REQUESTS`. No idempotency key: replaying a used token gets the generic 400.
- Command (not HTTP): `--spring.profiles.active=provision --crm.provision.business-name=... --crm.provision.slug=... --crm.provision.buyer-full-name=... --crm.provision.buyer-email=...`; exit code 0 or 1; the only stdout content is the link.
- Tables follow doc 04 conventions (singular names, eight audit columns plus `version`, `status` for record lifecycle, business states in their own columns). `role`: unique `(tenant_id, lower(name))` and one system role per business. `invitation`: unique `token_hash`, index on `membership_id`. Both have the standard tenant policy; the catalog guard test checks them.

## 11. Performance & Regression Matrix
| Changed Item | Dependent Component | Potential Failure | Risk | Regression Test | Result |
|---|---|---|---|---|---|
| `find_active_memberships` now requires ACTIVE membership | login, refresh, select-tenant, session check | Existing memberships (default ACTIVE) stop appearing | Low | `AuthFlowTest`, `MembershipIsolationTest` | PASSED 15-12-2026 |
| `tenant_membership.role_id` NOT NULL | test fixtures and any inserting code | Insert without role fails | Medium | all integration tests (fixtures now create the ADMIN role and an ACTIVE membership) | PASSED 15-12-2026 |
| New public path under `/api/v1/auth/` | size filter, Bearer resolver, limiter | Bearer header blocks accept, or limiter shared with login | Low | `InvitationFlowTest` | PASSED 15-12-2026 |
| Function count 2 to 4 | `SecurityDefinerGuardTest` | Count assertion fails | Low | itself | PASSED 15-12-2026 |

## 12. Rollout & Rollback Strategy
Nothing is deployed, so V4 is applied on a fresh database. Flyway migrations are forward-only; a mistake is fixed by V5. The command is a new profile and changes nothing at runtime when not used. The accept endpoint can be disabled by removing its permit rule.

## 13. Implementation Checklist
- [x] Owner approves this plan and ADR-0011 (15-12-2026)
- [x] Baseline `mvn test` before changes: exit code 0 (the 42 tests of the login step; the count was not printed because the run was quiet)
- [x] V4 migration, entities, repositories
- [x] ProvisioningService, InvitationService, accept endpoint
- [x] Provisioning command and operator notes (below)
- [x] Tests P-1 to P-12, then full `mvn test`: 61 tests, 0 failures, BUILD SUCCESS (first run had 2 failures caused by the tests themselves, a boolean read back as "t"; fixed in the tests, no code change)
- [x] `upcraft-security-review` of this step (section 15): 0 High, 1 Medium, 6 Low, none fixed yet
- [x] Owner chose to fix the Medium and the quick Lows (16-12-2026): findings 1, 2, 3, 6, 7 fixed (section 15 "Fix status"); full `mvn test`: 70 tests, 0 failures, BUILD SUCCESS
- [x] Commit approval: committed in `b807a51` (16-12-2026)

## 15. Security review (15-12-2026, read-only, by reading the code and the passed tests; no scanner, no load test)
Result: no High finding, 1 Medium, 6 Low. Nothing was changed by the review. Checked and found sound: all queries are parameterized (no string-built SQL; the two database functions use no dynamic SQL); the request body is a dedicated DTO with size limits (no mass assignment); the public endpoint ignores the Authorization header and is covered by the 4 KB body filter; every unusable token gets one identical body and counts against the address; the invitation is used by one UPDATE that decides a race; the account is activated only when it is still INVITED with no password, so an invitation can never overwrite a working password; a DISABLED membership or account refuses acceptance; INVITED and DISABLED memberships cannot sign in or keep a session (the per-request session check uses the ACTIVE-only function); both new functions pin the search path, are revoked from PUBLIC and are covered by the guard test; the runtime role cannot insert into `tenant` or `app_user` or delete roles; no token, password or buyer email appears in logs, in exception messages or in the captured test output (only the intended link line); invited accounts answer a login with the same 401 as an unknown email.

| # | Severity | Finding | Where | Proof / exploit path | Proposed fix |
|---|---|---|---|---|---|
| 1 | Medium | A lost or expired invitation cannot be replaced. The buyer's account stays INVITED for ever and the email can never be provisioned again (`EMAIL_ALREADY_REGISTERED`); recovery needs a hand-made database change, which the agent may not run | `PlatformProvisioningRepository`, V4 function, no resend yet | Link expires after 7 days (or is sent to the wrong chat): provisioning the same buyer again returns the email-taken refusal and the business exists with no usable Admin | Add a re-invite operation now: for a business whose Admin is still INVITED, revoke the open invitation and issue a new token (command option `--crm.provision.reinvite-business=<slug>`). Otherwise do it with the Users step, accepting the risk until then |
| 2 | Low | The link is printed to standard output. If the process runs under a service manager or container, the platform log collector keeps the link (a working Admin credential for up to 7 days) although the application log does not | `ProvisioningCommandRunner.printInvitation` | `journalctl` or `docker logs` of a provisioning run shows the link | Run the command from an interactive shell only (operator note), or write the link to a file readable only by the operator; shorten the default validity to 72 hours once resend exists |
| 3 | Low | The invitation page address is not checked: an `http://` address would put the token on the network in clear text | `ProvisioningCommandRunner.run` | `CRM_INVITATION_ACCEPT_URL=http://app.example.com/...` is accepted | Refuse any address that is not `https://`, except `http://localhost` and `http://127.0.0.1` for local work |
| 4 | Low | No audit trail for provisioning and acceptance (doc 10 rule 11 asks for every change to memberships and invitations in the audit log). Only application log lines with ids exist | `ProvisioningServiceImpl`, `InvitationServiceImpl` | Who created a business or accepted an invitation cannot be proven later | Add the `audit_log` table and write both events; planned, out of this step |
| 5 | Low | The runtime role gets UPDATE on all columns of `tenant_membership` (and on `app_user` from the login step) and INSERT on all columns of `role` and `tenant_membership`. Only a few columns need it | V4 grants | A future coding mistake or injection could change `role_id`, `user_id` or `is_system` of a membership or role. Row-Level Security still keeps it inside one business | Column-level grants in a later migration (already noted in ADR-0011) |
| 6 | Low | `crm.invitation.validity` accepts zero or negative values (links born expired) or very long ones | `CrmInvitationProperties` | Operator typo | Bound it, for example 1 hour to 30 days, with a validation annotation |
| 7 | Low | Password rule is length only (12 to 128): no check against the buyer's email or common passwords | `AcceptInvitationRequestDTO` | A buyer can choose `aaaaaaaaaaaa` | Reject a password equal to the email now (no dependency); a breached-password list needs an approved library |

### Fix status (16-12-2026; 70 tests pass, 9 new)
| # | Status | What was done | Test |
|---|---|---|---|
| 1 | Fixed | `--crm.provision.reinvite-business=<slug>` revokes the open invitation and issues a new one; refuses unless exactly one Admin is waiting; refuses when combined with creation details | `ProvisioningServiceTest.reinvite_*` (2), `InvitationFlowTest.accept_afterReinvite_onlyTheNewLinkWorks`, `ProvisioningCommandTest.command_whenReinviteRequested_*`, `command_whenReinviteAndCreationDetailsGiven_refusesToRun` |
| 2 | Mitigated by documentation only | Command Javadoc says to run it from an interactive terminal; default validity cut from 7 to 3 days (now that a lost link can be replaced). The link is still printed to stdout | none |
| 3 | Fixed | Only `https://`, or `http://` for localhost / 127.0.0.1, is accepted | `ProvisioningCommandTest.command_whenInvitationUrlIsPlainHttpOnARealHost_refusesToRun` |
| 4 | Open | Needs the `audit_log` table (later step) | n/a |
| 5 | Open | Column-level grants in a later migration | n/a |
| 6 | Fixed | Validity must be 1 hour to 30 days, otherwise the application does not start | `CrmInvitationPropertiesTest` (2) |
| 7 | Fixed (partly) | A password equal to the account email (any case) is refused with 400 `PASSWORD_NOT_ALLOWED`; the invitation stays usable. No breached-password list (needs an approved library) | `InvitationFlowTest.accept_whenPasswordIsTheEmail_isRefusedAndKeepsInvitationUsable` |

Not verified for the fixes: the re-invite command run from a real jar; two re-invites at the same moment (not tested; the newest of them would be the only usable one only if the second revoke runs after the first insert, so an operator should not run two at once).

Information, no change needed now:
- Business addresses (slugs) may later become sub-domains; reserved names (`admin`, `api`, `www`, `app`, `mail`) should be refused when sub-domain routing is designed.
- The per-address limit still depends on the real client address. Behind a reverse proxy all users share one address, so ten bad invitation tokens or wrong passwords from anyone could block login and accept for everyone. Same open item as the login step; must be solved before go-live.
- The future "invite an existing person to another business" flow cannot reuse this accept path: it activates only INVITED accounts with no password and refuses otherwise by design.
- The frontend accept page must read the token from the URL fragment, send it in the body and remove it from the address bar and history straight away.
- The link is a bearer credential: whoever holds it before the buyer becomes the Admin. Deliver it over a private channel.
- Not covered by this review: dependency vulnerabilities, load behaviour, deployment (TLS, proxy), the command run from a real jar.

## 14. Build notes (15-12-2026)
Differences from the plan as written, and what the owner should know:
- **Operator notes (how to create a business).** Set the usual database variables, `CRM_JWT_SECRET` and `CRM_INVITATION_ACCEPT_URL`, then start the backend with `--spring.profiles.active=provision --crm.provision.business-name="..." --crm.provision.buyer-full-name="..." --crm.provision.buyer-email=... [--crm.provision.business-slug=...]`. It prints the link once and ends. Send the link to the buyer privately. If the link is lost or expires there is no resend yet (see section 3).
- **Never run against the real command line yet.** The command was run only inside the tests (in-process, throwaway database). It has not been started from a jar against the local Docker database, and the real process exit code was not observed.
- **Extra code not in the plan:** `UuidV7Generator` (the new business id must exist before its first insert), `BadRequestException` with a 400 handler (for `INVALID_INVITATION`), `ConflictException` (no HTTP handler yet; only the command raises it), a composite foreign key so a membership can only point to a role of its own business, and `RoleRepository` without custom methods.
- **Throttling is shared with login.** Bad invitation tokens count in the same per-address limiter as wrong passwords (10 failures per 15 minutes per address). Same limits as before: per instance, and the address is the proxy's until client-address resolution is built.
- **Not verified:** a true concurrent race at database level (test pool has one connection), the command from a real jar, behaviour behind a proxy, dependency scan, load.
- **Open:** `spring-boot-starter-validation` approval; `app_user` still has UPDATE on all columns for the runtime role (narrow with column grants later, noted in ADR-0011).
