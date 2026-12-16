# Upcraft CRM Platform - IAM Users and invitations Plan

## Task Level: T3 (tenant membership, lock-out risk, global accounts, new email path)
## Status: Built and tested, 16-12-2026 (approved by the owner: "Approve, build it"). Committed in `ad1aa19` (16-12-2026). Handoff note: the access-matrix step was already committed and pushed (`af4f90d`, `ad94d10`), so no commit step was needed. Deviation from the plan: the signed-in accept endpoint is `POST /api/v1/auth/accept-invitation/signed-in` (a path outside `/api/v1/auth/` needs a chosen business, which a person in several businesses has not made yet); sections 6 and 10 below still show the first name.

## 1. Confirmed Understanding
- Business goal: the Admin of a business invites people, changes their role, disables and re-enables them, and can resend or revoke an invitation. A business always keeps at least one active Admin (doc 10 rules 3, 9, 11; doc 05 `/members`).
- In scope:
  - Members list, invite (new or existing account), change role, disable, enable, resend, revoke.
  - The authenticated accept step for an invitee who already has an account.
  - Sending the invitation email (new dependency, owner-approved by answer U-D1).
  - The last-admin guard, in code and in the database.
  - Forgetting cached rights and sessions on every membership change (finding 2 of the access-matrix review).
  - Audit entries for each action.
  - Abuse limits.
  - Narrowing the UPDATE grant on `tenant_membership`.
- Out of scope (non-goals): the Users screen, password reset ("forgot password"), self-service sign-up, changing a member's name or email, permanent deletion of a member, audit-log read endpoint, a platform console, column grants on `app_user`, client address behind a proxy, a persistent login limiter.

## 2. Owner decisions (answered 16-12-2026, all as recommended)
| ID | Question | Decision | Why it matters |
|---|---|---|---|
| U-D1 | How do invitations reach people? | **Email** via `spring-boot-starter-mail`, behind an interface. The Gmail app password goes only into a git-ignored `.env` the owner creates; I never ask for it | Returning the link to the Admin would let the Admin set the password of a global account |
| U-D2 | An invited email already has an account | **Sign in and accept** with the emailed link; nobody is added without consent; the Admin's answer is the same either way | Avoids both forced membership and leaking that an account exists |
| U-D3 | May an Admin give the Admin role to others? | **Yes** | Needed for the "at least one active Admin" rule to be survivable; the buyer is not a single point of failure |
| U-D4 | How is the last-admin rule enforced? | **Lock plus database trigger** | Concurrent demotions are the real risk; a trigger alone has the same race |

## 3. Assumptions and constraints
| Item | Class | Detail |
|---|---|---|
| One role per member per business | CONFIRMED (doc 10 section 8) | `tenant_membership.role_id` |
| `USERS` page is admin-only; only the system role passes | CONFIRMED (ADR-0012, `PageCode`) | Every member endpoint is `@RequiresAccess(page = USERS)` |
| `app_user` is global; the runtime role has SELECT and UPDATE but no INSERT | CONFIRMED (V2, V4) | New accounts only through a new `SECURITY DEFINER` function |
| The partial unique index allows one membership per (business, user) | CONFIRMED (V2) | A second invite of the same email is 409, not a duplicate |
| Login refuses an account with no active business (403 `NO_ACTIVE_BUSINESS`) | CONFIRMED (`AuthServiceImpl`) | Such an invitee cannot use the sign-in-and-accept link (known limit) |
| Only ACTIVE memberships count as Admins; the account's own status is not checked | ASSUMPTION | A platform-locked account is rare; counting it would need a join in the guard. Recorded as a limit |
| "Remove a member" is Disable; no permanent delete in release 1 | ASSUMPTION (doc 05 lists no DELETE of members) | Matches the soft-delete rule |
| An Admin may demote or disable themself if another active Admin remains | ASSUMPTION | The guard decides; their own session ends within the cache lifetime |
| Disabling affects this business only; the person's sessions for other businesses continue | ASSUMPTION | Sessions are per account; the business check already runs on every request |
| Limits: 200 members per business, 50 invitations per business per 24 hours, 60 s between resends of one member | ASSUMPTION (settings, changeable) | Keeps the list unpaged and stops use as an email relay |
| The mail dependency version comes from the Spring Boot dependency management | ASSUMPTION | Checked when the build runs; not yet verified |
| The lens servers `task-brief`, `contract-lens`, `verify-lens` failed to connect | FACT | Contract checked by reading code; verification by running `mvn` directly |

## 4. Pre-mortem and risks
- Weakest link: Gmail as the sender of a product you sell (daily cap, deliverability, a personal-looking From address). Mitigation: `InvitationEmailSender` interface, a visible `invitationEmailSent` flag, resend, and a per-business daily cap that also keeps us under the Gmail limit.
- Failure 1: a path leaves a business with no active Admin and no way back (the platform re-invite only handles a waiting Admin). Mitigation: lock, count and trigger; a real concurrent test; the trigger also refuses plain SQL.
- Failure 2: a disabled or demoted member keeps access. Mitigation: both caches are forgotten on this server after commit; another server is bounded by the 15 s lifetime; tests prove the calls and the next-request effect with the cache off. A multi-instance run is not planned.
- Failure 3: the invitation reveals or changes someone else's account. Mitigation: the Admin never sees a token; the same response for new and existing accounts; an existing account's name and password are never touched; the accept for an existing account must come from that account.
- Failure 4: abuse of the invite endpoint to send mail to arbitrary addresses. Mitigation: admin-only page, per-business daily cap, resend cooldown, no free text in the email, token in the URL fragment.
- Failure 5: a token or an email address ends up in logs or the audit log. Mitigation: audit holds ids only; a test scans audit rows and captured logs; the email sender never logs the link.
- Hidden requirement noted, not in this step: there is no password reset, so a member who forgets a password has no way back.

## 5. ADR
`docs/decisions/ADR-0013-users-and-invitations.md` (Proposed).

## 6. Acceptance criteria
| ID | Criterion (Given / When / Then) | Basis | Verified by (planned test) | Result |
|---|---|---|---|---|
| U-1 | Given the Admin, when inviting a new email with a role, then 201, the member is INVITED with that role, one INVITED account exists, the invitation stores only the token hash, the recorded email contains the accept link, and `MEMBER_INVITED` is audited | Confirmed | `MemberInviteTest.invite_whenNewEmail...` | Pass |
| U-2 | Given an email that already has an ACTIVE account in another business, when invited, then 201 with the same body shape, no second account, the member is INVITED, the email is the sign-in variant, and the other business is untouched | Confirmed (U-D2) | `MemberInviteTest.invite_whenEmailHasAccount...` | Pass |
| U-3 | Given U-1 and U-2, then status code, JSON field names and value types are identical | Confirmed | `MemberInviteTest.invite_responseDoesNotRevealExistingAccount` | Pass |
| U-4 | Given a member already in this business (any status, email in any letter case), when invited again, then 409 `MEMBER_ALREADY_EXISTS` and nothing changes | Confirmed | `MemberInviteTest.invite_whenAlreadyMember...` | Pass |
| U-5 | Given a non-admin role (even with every grantable page), when calling any member endpoint, then 403 and nothing is created or changed | Confirmed | `MemberAccessTest` (all five endpoints, non-admin with every grantable page, and no token) | Pass |
| U-6 | Given a member id of another business, when reading, changing, resending or revoking, then 404; an invite always lands in the caller's business | Confirmed | `MemberIsolationTest` | Pass |
| U-7 | Given a role id of another business, a deleted role or an unknown one, when inviting or changing role, then 404 / 400 and nothing is stored | Confirmed | `MemberInviteTest.invite_whenRoleNotUsable...`, `MemberUpdateTest.changeRole_whenRoleNotUsable...` | Pass |
| U-8 | Given an invited existing account signed in, when posting the token to `POST /invitations/accept`, then 204, the member is ACTIVE and `INVITATION_ACCEPTED` is audited; another account's token, a used token, an expired token or no sign-in give 400 `INVALID_INVITATION` / 401 and the member stays INVITED | Confirmed | `ExistingAccountAcceptTest` (path is `/auth/accept-invitation/signed-in`) | Pass |
| U-9 | Given an INVITED member, when resending, then a new link works and the old one does not; again within the cooldown is 429 `RESEND_TOO_SOON`; resend on ACTIVE is 409 `INVALID_MEMBER_STATE`; a DISABLED member that never accepted goes back to INVITED; audited | Confirmed | `MemberInvitationLifecycleTest.resend_*` | Pass |
| U-10 | Given an INVITED member, when revoking, then the member is DISABLED, the link stops working and `MEMBER_INVITATION_REVOKED` is audited; enabling a member that never accepted is 409 `INVALID_MEMBER_STATE` | Confirmed | `MemberInvitationLifecycleTest.revoke_*`, `revokedNeverAccepted_canBeReinvitedButNotEnabled` | Pass |
| U-11 | Given an ACTIVE member, when the Admin changes their role, then their next request uses the new rights, `MEMBER_ROLE_CHANGED` is audited with role ids, an outdated `version` is 409 `MEMBER_VERSION_CONFLICT`, and both caches are told to forget the business | Confirmed (review finding 2) | `MemberUpdateTest.changeRole_*` (with a spy on both caches) | Pass |
| U-12 | Given an ACTIVE member, when disabled, then their next request is refused, they cannot select this business, other businesses of the same account still work, enabling restores access, and both are audited | Confirmed | `MemberUpdateTest.disableThenEnable_*`, `disable_whenAccountHasAnotherBusiness_*` | Pass |
| U-13 | Given one active Admin, when disabling, demoting or re-roling them, then 409 `LAST_ADMIN_REQUIRED` and nothing changes; with a second ACTIVE Admin it works; a second Admin who is only INVITED does not count | Confirmed (doc 10 rule 3) | `LastAdminGuardTest.sequential_*` | Pass |
| U-14 | Given two active Admins and two requests that demote each other at the same moment, then exactly one succeeds, the other is 409, and one Admin remains | Confirmed (U-D4) | `LastAdminGuardTest.concurrent_*` (HTTP; the test pool has one connection, so the real lock race is `MemberSchemaTest.trigger_whenTwoConnectionsDemote...`) | Pass |
| U-15 | Given plain SQL as the runtime role that would remove the last active Admin (status, role or soft delete), then the database refuses it | Confirmed (U-D4) | `MemberSchemaTest.trigger_*` (includes a two-connection race) | Pass |
| U-16 | Given 200 members, when inviting, then 409 `MEMBER_LIMIT_REACHED`; given 50 invitations in 24 hours, then 429 `INVITATION_LIMIT_REACHED`; counts come from the database | Assumption | `MemberLimitsTest` (limits lowered to 5 and 3 for the class) | Pass |
| U-17 | Given a mail sender that fails, when inviting, then 201 with `invitationEmailSent: false`, the member and invitation exist, no token is logged, and a resend after the cooldown works | Confirmed | `MemberInviteTest.invite_whenEmailFails...` | Pass |
| U-18 | Given two businesses inviting the same new email, when the person sets a password with one token, then the other token is refused on the public endpoint, stays usable on `POST /invitations/accept`, and no password was overwritten | Confirmed (found while reading) | `ExistingAccountAcceptTest.twoBusinessesInviteSameNewEmail...` | Pass |
| U-19 | Given the runtime role, then it cannot change `tenant_id` or `user_id` of a membership, cannot INSERT into `app_user` directly, and `create_invited_account` refuses to run with no business bound | Confirmed | `MemberSchemaTest.runtimeRole_*`, `createInvitedAccount_whenNoBusinessIsBound...` | Pass |
| U-20 | Given every action above, then its audit row is read back with the right action, actor and entity, and no email address or token is in any audit row or captured log; also read back the provisioning, re-invite and acceptance rows (gap from the access-matrix step) | Confirmed | `MemberAuditTest` (both cases; the read-back of provisioning, re-invite and acceptance rows is in the same class) | Pass |
| U-21 | Given the new endpoints, then the start-up guard passes, `GET /members` lists with a role name per member and no password hash or token, and the endpoint-by-role table covers them | Confirmed | `EndpointAccessGuardTest`, `MemberListTest`, `MemberAccessTest` | Pass |
| U-22 | Given the existing suite, then all 116 tests still pass | Confirmed | `mvn test` | Pass: 157 tests, 0 failures (116 old + 41 new); one old test, `AuthFlowTest.accessToken_afterMembershipRemoved_isRefused`, removed the only Admin by SQL and was changed to keep a second Admin, because the new trigger now forbids that |

## 7. Options considered
| Option | Pattern | Speed / queries | Complexity | Pros | Cons / risks | Decision |
|---|---|---|---|---|---|---|
| Delivery A | API returns the link to the Admin | none | Low | No dependency | Admin can take over a global account; reveals account existence | Rejected |
| Delivery B | Email through an interface, first sender SMTP | one SMTP call per invite or resend | Medium | The token goes only to the invitee | Dependency, mail setup, Gmail limits | **Selected (U-D1)** |
| Existing account A | Add as ACTIVE at once | none | Low | Simple | No consent; reveals existence | Rejected |
| Existing account B | Token plus signed-in accept | one extra endpoint | Medium | Consent, no leak | Invitee needs an active business to sign in | **Selected (U-D2)** |
| Guard A | Count in the service | 1 count | Low | Simple | Racy, bypassable | Rejected |
| Guard B | Lock role row, count, trigger backstop | 1 lock + 1 count | Medium | Safe under concurrency and from SQL | One more migration function | **Selected (U-D4)** |
| Guard C | Trigger only | 1 count | Low | Closest to data | Same race without a lock | Rejected |
| Send timing A | Inside the transaction | | | | A slow SMTP holds a connection and rolls back on failure | Rejected |
| Send timing B | After commit, in the request thread, with timeouts | | | Simple, result known | Adds SMTP time to the request | **Selected** (async queue is a later option) |

## 8. Architecture and data flow

**Member states**
| From | Action | To | Rule |
|---|---|---|---|
| (none) | invite | INVITED | Counts toward the member and daily limits |
| INVITED | accept (public with password, or signed-in) | ACTIVE | Existing step; new signed-in variant |
| INVITED | resend | INVITED | Old links revoked; cooldown |
| INVITED | revoke | DISABLED | Open links revoked |
| DISABLED, never accepted | resend | INVITED | |
| DISABLED, accepted before | enable | ACTIVE | Refused if never accepted |
| ACTIVE | disable | DISABLED | Last-admin guard |
| ACTIVE | change role | ACTIVE | Last-admin guard when leaving the Admin role |

"Accepted before" means an invitation of that member has `accepted_at` set.

**Invite (new or existing)**: tenant is bound by the request filter. In one write transaction: member and daily limits; role must exist in this business; call `create_invited_account(user id, email, full name)` (returns the account id and whether it was created; never shown to the caller); insert the INVITED membership (a clash on the unique index is 409); store the invitation (hash only); audit. After the commit: send the email (new-account link or sign-in link by account state), then answer 201 with `invitationEmailSent`. If the account exists but is still INVITED (a buyer waiting elsewhere) the new-account link is used; see U-18.

**Change role or status**: one write transaction: lock the Admin role row, load the member, check `version`, apply the transition, count active Admins if the change can reduce them, save, audit. After the commit: forget the business in `CallerAccessCache` and `SessionValidityCache`.

**Accept for an existing account**: signed-in caller posts the token; look it up by hash (existing function); require the invitation's account to be the caller; in a transaction bound to the invitation's business, mark accepted and activate the membership; audit. Every refusal is the same 400.

**Classes**: `MemberController`, `MemberService` / `MemberServiceImpl`, `InvitationController` (new accept method), `InvitationService` / `InvitationServiceImpl` (new method), `InvitationEmailSender` (interface), `SmtpInvitationEmailSender`, `DisabledInvitationEmailSender` (used when mail is switched off; logs "not sent", never the link), `InvitationLinkBuilder`.

## 9. Affected code
| # | File | Class / component | Change | Purpose |
|---|---|---|---|---|
| 1 | `pom.xml` | dependencies | Modified | `spring-boot-starter-mail` (owner-approved) |
| 2 | `db/migration/V6__members_invitations_and_last_admin_guard.sql` | migration | New | `create_invited_account`, last-admin trigger, narrowed UPDATE grant on `tenant_membership`, index for the daily count |
| 3 | `iam/entity/TenantMembershipEntity` | entity | Modified | `roleId` becomes updatable |
| 4 | `iam/repository/TenantMembershipRepository`, `RoleRepository`, `InvitationRepository`, `AppUserRepository` | repositories | Modified | Members query (join for email and name), role-row lock, daily count, accepted-before check, account creation call |
| 5 | `iam/service/MemberService`, `impl/MemberServiceImpl` | service | New | All member operations and the guard |
| 6 | `iam/service/impl/InvitationServiceImpl`, `InvitationService` | service | Modified | Signed-in accept |
| 7 | `iam/controller/MemberController`, `InvitationController` | controllers | New / Modified | Endpoints, with `@RequiresAccess(USERS)` and `@AnyAuthenticated` |
| 8 | `iam/dto/request`, `iam/dto/response` | DTOs | New | Invite, update, accept; member response |
| 9 | `iam/security/SessionValidityCache`, `SessionValidityChecker` | cache | Modified | `forgetBusiness` |
| 10 | `notification/mail/*` | sender and link builder | New | Email delivery |
| 11 | `iam/config/CrmInvitationProperties`, `CrmSecurityProperties`, new `CrmMailProperties` | settings | Modified / New | Join link, limits, mail on/off and From |
| 12 | `audit/enums/AuditAction`, `AuditEntityType` | enums | Modified | Six actions, `MEMBERSHIP` |
| 13 | `common/enums/ErrorCode`, `GlobalExceptionHandler` | errors | Modified | `MEMBER_ALREADY_EXISTS`, `MEMBER_VERSION_CONFLICT`, `LAST_ADMIN_REQUIRED`, `INVALID_MEMBER_STATE`, `MEMBER_LIMIT_REACHED`, `INVITATION_LIMIT_REACHED`, `RESEND_TOO_SOON` |
| 14 | `.env.example`, `application*.properties`, `TestSecurityProperties` | config | Modified | Mail settings without values; test settings |
| 15 | Docs: `05-api-design.md`, `10-roles-and-access.md`, `AGENTS.md`, this plan | docs | Modified | Contract, state table, status |

## 10. API contracts and database design
- `GET /members` returns an array: `{ id, email, fullName, roleId, roleName, status, invitationExpiresAt, lastLoginAt, version }`. `fullName` is shown only once the member has accepted. At most 200 rows, one query. `Cache-Control: no-store`.
- `POST /members` body `{ email, fullName, roleId }` returns 201 `{ member, invitationEmailSent }`. Email is trimmed, lower-cased and validated; full name 1 to 150 characters (ignored for an existing account).
- `PATCH /members/{id}` body `{ roleId?, status?, version }`, `status` is `ACTIVE` or `DISABLED`; at least one change; 200 with the member.
- `POST /members/{id}/resend-invite` returns 200 `{ member, invitationEmailSent }`.
- `DELETE /members/{id}/invitation` returns 204.
- `POST /invitations/accept` body `{ token }`, signed-in, returns 204; 400 `INVALID_INVITATION` for every unusable token; counted against the caller's address like the public endpoint.
- Errors are problem+json with `code` and `traceId` as before (409 `MEMBER_ALREADY_EXISTS`, `MEMBER_VERSION_CONFLICT`, `LAST_ADMIN_REQUIRED`, `INVALID_MEMBER_STATE`, `MEMBER_LIMIT_REACHED`; 429 `INVITATION_LIMIT_REACHED`, `RESEND_TOO_SOON`).
- Migration V6 (forward-only): `create_invited_account(uuid, varchar, varchar) RETURNS TABLE(user_id uuid, was_created boolean, account_status varchar)`, `SECURITY DEFINER`, fixed search path, refuses when no business is bound, EXECUTE only for the runtime role; trigger `trg_tenant_membership_keep_admin` (AFTER UPDATE, row level, takes the Admin role row lock, refuses with `check_violation` when no ACTIVE Admin membership would remain); `REVOKE UPDATE ON tenant_membership`, then column-limited UPDATE; `idx_invitation_tenant_created (tenant_id, created_at)`.

## 11. Performance and regression matrix
Targets (not measured): `GET /members` one query, under 100 ms at 200 rows on the test database. `PATCH` about 6 statements. `POST /members` is dominated by the SMTP call (timeouts: connect 5 s, read 10 s); this is the known cost of sending inside the request. Little's law: 50 invitations a day per business is far below any pool limit.

| Changed item | Dependent | Potential failure | Risk | Regression test | Result |
|---|---|---|---|---|---|
| Narrowed UPDATE on `tenant_membership` | login `last_login_at`, invitation acceptance, provisioning | A column the code updates is missing from the grant | Medium | `AuthFlowTest`, `InvitationFlowTest`, `ProvisioningServiceTest`, `MemberSchemaTest` | Not run |
| Last-admin trigger | provisioning (buyer INVITED to ACTIVE) | Trigger fires on first activation | Low (it acts only when the old row is an ACTIVE Admin) | `InvitationFlowTest`, `ProvisioningServiceTest` | Not run |
| `roleId` updatable | role deletion rule, access provider | Stale role read | Low | `RoleEndpointsTest`, `AccessEnforcementTest` | Not run |
| `SessionValidityCache.forgetBusiness` | every request | Cache bug logs users out | Low | `SessionValidityCacheTest` (new), `AuthFlowTest` | Not run |
| New endpoints | start-up guard, endpoint table | An unmarked endpoint stops the app | Low | `EndpointAccessGuardTest`, `MemberAccessTest` | Not run |
| New dependency | build, start-up | Mail auto-configuration needs settings | Medium | Full `mvn test`; start with mail off | Not run |
| Existing accept endpoint | invitation flow | Account already ACTIVE gives the wrong answer | Medium | `InvitationFlowTest`, U-18 | Not run |

Result of the regression column (added after the build): every test named above ran in the full `mvn test` and passed (157 tests, 0 failures); the "Not run" cells were not edited one by one.

## 12. Rollout and rollback
- Order: V6 migration, then the application. Mail is off by default (`crm.mail.enabled=false`); with it off, invitations are created and the response says `invitationEmailSent: false`, so no link is lost silently and the application starts without any mail secret.
- To turn mail on, the owner creates a git-ignored `.env` with the SMTP settings. The agent never reads or asks for the password.
- Rollback: redeploy the previous application; V6 stays (extra function, trigger and tighter grant do no harm to older code, which did not change memberships). The trigger would only matter if someone changed membership by SQL.
- Not deployed anywhere; nothing is released to `upcraft.tech`.

## 13. Implementation checklist
- [x] Owner approves this plan and ADR-0013 ("Approve, build it", 16-12-2026)
- [x] Baseline `mvn test` (116 tests) recorded
- [x] V6 migration, entity change, repositories
- [x] `SessionValidityCache.forgetBusiness` and its test
- [x] Mail dependency, properties, sender interface, SMTP and disabled implementations (no separate link builder: the link is built in `MemberServiceImpl`)
- [x] `MemberService`, guard, audit actions, error codes
- [x] `MemberController`, signed-in accept
- [x] Tests U-1 to U-21, then full `mvn test` (U-22): 157 tests, 0 failures
- [x] `upcraft-security-review` (section 15)
- [x] Update doc 05, doc 10, `AGENTS.md`, this plan's results
- [x] Commit approval (exact commands shown first): committed in `ad1aa19` (16-12-2026)

## 14. Not verified yet / known limits
Verified by `mvn test` on a throwaway PostgreSQL 16 container: everything in section 6 (157 tests, 0 failures). Not verified:
- Sending through a real SMTP server: tests use a recording sender only; the SMTP class compiles and its start-up wiring with `crm.mail.enabled=true` was not run.
- Timing and load: no latency or load figure was measured; the targets in section 11 are still targets.
- Two application servers at once: the cache lifetime bounds staleness, but it was not tested end to end.
- The lock race through HTTP: the test pool has one connection, so the real two-writer race is proven at the database (`MemberSchemaTest`), and the HTTP test only proves "exactly one succeeds".
- The `contract-lens`, `task-brief` and `verify-lens` servers did not connect; the contract was checked by reading code and verification was by running `mvn` directly.

Known limits: sending mail inside the request (SMTP timeouts 5 s and 10 s); Gmail daily cap; an invitee with no active business cannot sign in to accept; platform-locked accounts still count as Admins; no password reset; any Admin can create a password-less account for any email address (see section 15, finding 1).

## 15. Security review (16-12-2026, diff review by reading the new code and the tests)
- **Finding 1 [Low-Medium] Email squatting:** an Admin of any business can create an INVITED account for any address. Provisioning refuses an address that already has an account, so a hostile Admin could block a competitor's purchase until the platform operator clears it. Not fixed (needs a platform-side rule: adopt an INVITED account that has no membership). Recorded as a known limit.
- **Finding 2 [Low-Medium] Mail relay:** an Admin can make the platform email any address, 50 a day per business, with that business's name in the subject. Limited by the daily cap and the resend cooldown; the body has no free text from the Admin. Accepted for release 1.
- **Finding 3 [Low] Plain SMTP downgrade:** STARTTLS was enabled but not required. Fixed: `starttls.required=true` and `ssl.checkserveridentity=true` in `application.properties` (not run against a real server).
- **Finding 4 [Info] Person in several businesses:** their token names no business yet; checked by `ExistingAccountAcceptTest.acceptSignedIn_whenCallerHasNotChosenABusiness_stillWorks`.
- Checked and clean: object-level access (every member id is read under Row-Level Security, another business's id is 404); the Admin never receives a token; the response is the same for new and existing accounts; audit rows and logs hold ids only (tested); all queries are parameterised; request bodies map to DTOs only; the last-admin trigger runs with the caller's rights, not as the table owner; the runtime role's UPDATE on `tenant_membership` is limited to ten columns (tested).
