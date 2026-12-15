# Upcraft CRM Platform - IAM login (Phase 0, step "IAM base") Plan

## Task Level: T3 (authentication, tenant binding)
## Status: In progress. Owner said "Yes, build login" on 15-12-2026 and approved the three dependencies (see section 2). This file is the API contract; the parent plan is `14-12-2026 - upcraft-crm-platform_phase0-foundations_plan.md` (AC-11 to AC-13).

## 1. Scope
In: login, refresh with rotation and reuse detection, logout, select-tenant, `GET /api/v1/me`, tenant context filter, problem-details errors, trace id, `ErrorCode`, audit base entity, migration V2 (membership, refresh token, lockout columns, membership lookup function).
Out (later steps): invitations and provisioning, roles and the page-access matrix (`role_id` is added to `tenant_membership` in that migration), MFA, per-IP rate limiting (needs an approved library; only account lockout is built now), password reset, OpenAPI client generation.

## 2. Decisions and assumptions
| Item | Status | Detail |
|---|---|---|
| Dependencies: `spring-boot-starter-security`, `spring-boot-starter-oauth2-resource-server` (BOM-managed, Spring Security 7.0.9), `org.bouncycastle:bcprov-jdk18on:1.87` (pinned) | CONFIRMED by owner 15-12-2026 | MapStruct 1.6.3 is on the approved-library list. `spring-boot-starter-validation` is needed for `@Valid` (api-design rule); it is BOM-managed and was NOT in the approval, so it is reported to the owner. |
| Password hashing | CONFIRMED (ADR-0009) | `DelegatingPasswordEncoder`, default `argon2` (OWASP minimum: 19 MiB, 2 iterations, 1 lane), `bcrypt` accepted. Real login time is measured in a test and written to ADR-0009. |
| Errors | CONFIRMED (ADR-0010) | RFC 9457 problem+json with `code`, `traceId`, `errors`. |
| Lockout: 5 failed attempts, 15 minutes | ASSUMPTION (default from the parent plan, question 5) | Counted per account in the database. A locked account answers exactly like a wrong password (401 `INVALID_CREDENTIALS`) so an attacker cannot learn which emails exist. After the lock expires one more wrong password locks again. |
| Access token: JWT HS256, 15 minutes, secret from env `CRM_JWT_SECRET` (at least 32 characters) | ASSUMPTION | Asymmetric keys are only needed when other services verify tokens. Claims: `sub` (user id), `tid` (tenant id, absent until a business is chosen), `iss`, `aud`, `iat`, `exp`, `jti`. |
| Refresh token: 256-bit random, only its SHA-256 hash is stored, 14 days, cookie `crm_refresh`, `HttpOnly`, `Secure` (configurable off for local http), `SameSite=Strict`, path `/api/v1/auth` | ASSUMPTION (SPA and API share one site) | Rotation on every use. A rotated or revoked token presented again revokes the whole family (AC-12). Two tabs refreshing at the same instant would trip this; accepted for now. |
| One role per user per business | CONFIRMED (doc 10) | Roles do not exist yet, so membership has no `role_id` and tokens carry no authorities. |
| Membership lookup before a tenant is known | DESIGN | `tenant_membership` is a normal RLS table (guard test stays strict, no allow-list). Login reads it through `find_active_memberships(user_id)`, a function that sets a transaction-local `app.login_user_id` which a second policy branch accepts, then clears it. |
| `app_user` is global | KNOWN RISK | The runtime role may SELECT/UPDATE it with no tenant filter (login needs lookup by email). Mitigation: the repository only offers by-id and by-email methods; revisit with a security review before any "list users" feature. |

## 3. API contract (all JSON, errors are problem+json)
Rate class "login" (target p95 under 500 ms including one Argon2id hash; payload under 2 KB). None of these endpoints lists data, so no paging; none is cached (`Cache-Control: no-store`). Login is not idempotent-keyed (it creates no business data).

| Endpoint | Auth | Request | Success | Errors |
|---|---|---|---|---|
| `POST /api/v1/auth/login` | none | `{email, password}` (email valid, max 320; password 1 to 128) | 200 `AuthSessionResponseDTO` + refresh cookie | 400 `VALIDATION_FAILED`; 401 `INVALID_CREDENTIALS` (unknown email, wrong password, locked, disabled); 403 `NO_ACTIVE_BUSINESS` (valid password, no active business); 429 `TOO_MANY_REQUESTS` with `Retry-After` (address over its failure limit, or the server is busy hashing) |
| `POST /api/v1/auth/select-tenant` | Bearer + cookie | `{tenantId}` | 200 `AuthSessionResponseDTO` (new access token, rotated cookie) | 400; 401 `UNAUTHENTICATED` / `INVALID_REFRESH_TOKEN`; 403 `NOT_A_MEMBER` |
| `POST /api/v1/auth/refresh` | cookie | none | 200 `AuthSessionResponseDTO` + rotated cookie | 401 `INVALID_REFRESH_TOKEN` (also clears the cookie; reuse revokes the family) |
| `POST /api/v1/auth/logout` | cookie | none | 204, family revoked, cookie cleared | never fails on a missing or unknown cookie |
| `GET /api/v1/me` | Bearer | none | 200 `MeResponseDTO` | 401 `UNAUTHENTICATED` |

`AuthSessionResponseDTO`: `accessToken`, `tokenType` ("Bearer"), `expiresInSeconds`, `tenant` (`{id, name}` or null), `tenants` (list of `{id, name}`, bounded by the user's memberships), `tenantSelectionRequired` (true when the user has several businesses and none is chosen yet). One business: it is chosen automatically at login.
`MeResponseDTO`: `userId`, `email`, `fullName`, `tenant` (or null).
Every authenticated request is also refused with 401 `UNAUTHENTICATED` when its session was logged out, revoked or expired, the account is no longer ACTIVE, or the business in the token is no longer an active membership (section 4a). Framework errors keep their own status: 404 `RESOURCE_NOT_FOUND`, 405 `METHOD_NOT_ALLOWED`, 415 `UNSUPPORTED_MEDIA_TYPE`, other 400 `BAD_REQUEST`.
Any authenticated request without `tid` outside `/api/v1/auth/**` and `/api/v1/me` gets 403 `TENANT_NOT_SELECTED` (ADR-0008 mitigation).

## 4. Acceptance criteria (parent AC-11 to AC-13 plus ADR-0009/0010 tests)
| ID | Criterion | Verified by | Result |
|---|---|---|---|
Run 15-12-2026: `mvn test`, 20 tests, 0 failures (real PostgreSQL 16.16 in Testcontainers, application connected as `app_runtime`).
| L-1 | Correct login returns an access token and an HttpOnly refresh cookie | `AuthFlowTest.login_whenCredentialsCorrect_returnsTokenAndHardenedCookie` | PASSED |
| L-2 | After 5 wrong passwords a 6th attempt, even with the right password, is refused with the same 401 body as a wrong password and as an unknown email (AC-11) | `AuthFlowTest.login_afterFiveWrongPasswords_refusesEvenCorrectPasswordWithSameAnswer` | PASSED |
| L-3 | A used refresh token presented again revokes the whole family; the newest token then fails too (AC-12) | `AuthFlowTest.refresh_whenTokenIsReused_revokesTheWholeFamily` | PASSED |
| L-4 | A user in two businesses gets `tenantSelectionRequired`; after select-tenant a plain-SQL read in the request's transaction sees only that business (AC-13) | `AuthFlowTest.selectTenant_whenUserHasTwoBusinesses_bindsDatabaseTransactionToChosenOne` (uses a test-only probe endpoint in `src/test`) | PASSED |
| L-5 | A token without a tenant gets 403 on a tenant endpoint; no or bad token gets 401 problem+json with a trace id | `AuthFlowTest` (L-4 test and `protectedEndpoint_withoutOrWithBadToken_...`) | PASSED |
| L-6 | New hashes start with `{argon2}`, a `{bcrypt}` hash still verifies and is flagged for upgrade, a wrong password fails; no password, hash, access token or refresh token appears in the test log | `PasswordEncoderTest` (3 tests) plus a text search of the full test output | PASSED |
| L-7 | Validation failure returns problem+json with `code`, `traceId`, field `errors`; an unexpected error returns a generic body without internal text | `AuthFlowTest.errors_whenInputInvalidOrServerFails_...` | PASSED |
| L-8 | With no business bound the runtime role sees no `tenant_membership` rows; the function returns only the asked user's businesses and leaves no setting behind; a bound business sees only its own rows | `MembershipIsolationTest` (3 tests) | PASSED |
Additional passing tests: no active business gives 403 `NO_ACTIVE_BUSINESS`; selecting a foreign business gives 403 `NOT_A_MEMBER`; logout revokes the session and works without a cookie.
Argon2id cost measured on this PC (19456 KiB, 2 iterations, 1 lane): median 54 ms to hash and 55 ms to check over 7 runs (`PasswordEncoderTest.argon2Cost_whenMeasured_...`). Not measured on server hardware or under parallel logins.
NOT verified: expired refresh token; behaviour of two parallel refreshes; token expiry after 15 minutes; CORS; production profile (swagger is switched off by default, not tested).

## 4a. Security review fixes (15-12-2026, findings 1 to 4)
Run 15-12-2026 after the fixes: `mvn test`, 36 tests, 0 failures. The log of that run holds no password, hash, token or client address.

| Finding | Change | Proven by |
|---|---|---|
| 1 High: login flood exhausts server and DB pool | Login no longer holds a database transaction while hashing (read, hash, then one short write transaction). `PasswordHashGate` allows 4 hashes at once (`crm.security.password-hash-concurrency`), a 5th waits 500 ms then gets 429. `LoginAttemptLimiter` refuses an address with 10 failures in 15 min with 429 + `Retry-After` before any hashing. All counters have a fixed size (10 000 entries, least recently used dropped). | `PasswordHashGateTest` (2), `LoginAttemptLimiterTest`, `AuthFlowTest.login_whenAddressFailedTooOften_isRefusedWith429` |
| 2 Medium: attacker locks out a known user | The 5-wrong-password lock now applies to one (account, address) pair, so another address cannot lock the owner out. The account-wide lock needs 30 wrong passwords from all addresses together (`crm.security.account-lock-failure-threshold`). | `LoginAttemptLimiterTest`, `AuthFlowTest.login_whenAnotherAddressGuessedWrong_ownerCanStillSignIn`, existing lockout test still passes |
| 3 Medium: unknown URL / wrong method / wrong content type gave 500 + ERROR log | `GlobalExceptionHandler` extends Spring's `ResponseEntityExceptionHandler`; framework errors keep their status (404, 405 + `Allow`, 415, 400) with problem+json and a code. | `AuthFlowTest.frameworkErrors_...`; only the deliberate crash test writes an ERROR line |
| 4 Medium: access token valid 15 min after logout/disable/removal | The token carries a session id (`sid`). `TenantContextFilter` asks `SessionValidityChecker` on every authenticated request: session not revoked/reused/expired, account ACTIVE, business still an active membership. Valid answers are cached 15 s (`crm.security.session-validity-cache-ttl`, 0 turns it off); logout and reuse detection clear the entry at once. | `AuthFlowTest.accessToken_after{Logout,AccountDisabled,MembershipRemoved,RefreshTokenReuse}_isRefused`, `SessionValidityCacheTest` (3) |

Low findings 5 to 9, fixed the same day. Run: `mvn test`, 42 tests, 0 failures; no password, hash, token or client address in the log.

| Finding | Change | Proven by |
|---|---|---|
| 5 Low: no body size limit | `AuthRequestSizeLimitFilter` (before security) answers 413 `PAYLOAD_TOO_LARGE` when a POST to `/api/v1/auth/**` declares more than 4096 bytes (`crm.security.auth-request-max-bytes`), and 411 `LENGTH_REQUIRED` for a chunked body with no declared length. | `AuthFlowTest.authEndpoint_whenBodyTooLarge_isRefusedWith413` (411 path not tested) |
| 6 Low: expired Bearer blocks refresh | Login, refresh and logout ignore the Authorization header (custom `BearerTokenResolver`). Other endpoints are unchanged. | `AuthFlowTest.refresh_whenExpiredBearerHeaderIsSent_stillWorksFromTheCookie` |
| 7 Low: sessions never end | A session may last at most 30 days from login (`crm.security.session-absolute-lifetime`); each renewed token expires no later than that. Older sessions are revoked on the next refresh. Start time = first token's `created_at` (one extra indexed query per refresh, no migration). | `AuthFlowTest.refresh_whenSessionOlderThanAbsoluteLifetime_isRefused`, `refresh_whenNearAbsoluteEnd_newTokenNeverOutlivesTheSession` |
| 8 Low: lookup functions | `V3__harden_security_definer_functions.sql` pins `search_path = pg_catalog, pg_temp` and qualifies every table as `public.x` in `resolve_api_key_tenant` and `find_active_memberships` (V1 and V2 untouched). A guard test fails if any SECURITY DEFINER function in `public` lacks the pinned path. | `SecurityDefinerGuardTest`; all login and membership tests still pass on V3 |
| 9 Low: foreign cookie kills owner's session | `select-tenant` checks that the cookie belongs to the account in the access token before rotating; a mismatch is refused (401 `INVALID_REFRESH_TOKEN`) and the cookie owner's session is left alone. | `AuthFlowTest.selectTenant_whenCookieBelongsToAnotherAccount_isRefusedAndOwnerSessionSurvives` |

Behaviour change: access tokens issued before the session-check change have no `sid` and are refused (log in again). Nothing is deployed yet.
Not verified: behaviour under real load (no load test, so the hashing limit of 4 and wait of 500 ms are untuned guesses); the 15 s cache on a second server instance; the per-address limit behind a reverse proxy.

## 5. Risks
- Weakest link: the membership policy's second branch. Mitigation: it is set only inside the function and cleared in it; L-8 proves a plain query sees nothing.
- Token theft: short access token, hashed rotating refresh token with reuse detection, `HttpOnly` + `SameSite=Strict` cookie, session checked on every request.
- Brute force: per-address and per-(account, address) counters in memory plus a high account-wide lock. The counters are per server instance: with N instances the real limit is N times higher.
- Client address: the limits use `request.getRemoteAddr()`. Behind a reverse proxy that is the proxy's address, so every user would share one limit (10 failures in 15 min blocks everyone). The deployment must resolve the real client address (for example `server.forward-headers-strategy=native` with a proxy that overwrites `X-Forwarded-For`) before this goes live. Not configured yet because the deployment is not decided.
- Security review 15-12-2026: all nine findings are fixed (section 4a). Not covered by that review and still open: dependency vulnerability scan, TLS/proxy/HSTS settings (depend on deployment), load test.
