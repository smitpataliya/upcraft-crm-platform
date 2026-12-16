# Upcraft CRM Platform - Frontend shell, sign-in, Users and Roles screens Plan

## Task Level: T2 (new project folder, tokens in the browser, six screens on a finished API; no new architecture, the stack is ADR-0004)
## Status: Draft, 16-12-2026. Waiting for the owner to confirm the defaults in section 2 (veto only; nothing is hard to reverse except the same-origin rule, which the backend cookie already forces).

## 1. Confirmed Understanding
- Business goal: the first screens a business owner can actually use. A buyer opens the invitation link, sets a password, signs in, sees an app shell whose menu follows their role, and the Admin manages **Users** and **Roles and access**. This closes the "Frontend shell, login, `DataTable`" and "Conventions and OpenAPI to TypeScript pipeline" items of the Phase 0 plan.
- In scope (all are built on endpoints that exist and are tested, 157 backend tests):
  - Project `frontend/`: Vite + React + TypeScript (strict), Tailwind v4, shadcn/ui, TanStack Router / Query / Table, React Hook Form + Zod, i18next, Vitest, Testing Library, MSW, Playwright.
  - Typed API client generated from the backend OpenAPI document (`openapi-typescript` + `openapi-fetch`).
  - Public pages: sign in, choose business, accept invitation (new person sets a password), join (existing person signs in and accepts).
  - App shell: sidebar menu from the page registry and the caller's rights, business switcher, user menu, sign out, 403 / 404 pages, a Dashboard placeholder.
  - Internal kit: `DataTable`, `FormField`, `ConfirmDialog`, `EmptyState`, `PageHeader`, toast, error mapper for problem+json.
  - Screens: **Users** (list, invite, change role, disable / enable, resend, revoke) and **Roles and access** (list, create, clone, rename, delete, the page by Read / Write matrix).
- Out of scope (non-goals): any CRM module (contacts, leads, deals; no backend yet), tenant branding settings screen (no backend), password reset (no backend), self-service sign-up, command palette, saved views, dark-mode polish beyond tokens, mobile layouts below tablet width, the public support page (lives in the upcraft.tech project), CI workflow (separate Phase 0 item), editing `backend/`.

## 2. Assumptions, constraints and defaults (veto = tell me)
| Item | Class | Detail |
|---|---|---|
| Stack | CONFIRMED | ADR-0004 and doc 06; nothing outside doc 06 section 3 is added without owner approval |
| Folder `frontend/` in this repository, package manager **npm** | DEFAULT | Doc 06 section 4 shows `frontend/`; workspace commands list npm |
| **Same-origin deployment**: the SPA and the API are on one origin (Vite proxy `/api` to `localhost:8080` in development, a reverse proxy in production) | CONFIRMED by code | The refresh cookie is `HttpOnly`, `SameSite=Strict`, path `/api/v1/auth` (`CrmSecurityProperties`); a SPA on another site would never send it. CORS stays unused |
| Access token only in memory; refresh by the cookie; a page reload calls `POST /auth/refresh` first | DEFAULT | Nothing secret in `localStorage` / `sessionStorage` |
| English only, strings through i18next from day one | DEFAULT (doc 06) | |
| Visual direction: calm, dense, professional; neutral slate with one accent colour; light theme first, all colours as CSS variables in `styles/tokens.css` so tenant branding can be added later | DEFAULT | Product name shown as "Upcraft CRM" (placeholder, as in `AGENTS.md`) |
| The backend has never been run outside tests (`AGENTS.md`); starting it needs `docker compose up` (owner approval) | FACT | So the frontend is built and tested against MSW mocks first; one **owner-run smoke test against the real backend** is a gate (F-14) |
| springdoc 3.3.0 is on the classpath but switched off | VERIFIED 16-12-2026 (S0) | It works on Spring Boot 4.0.10. `OpenApiDocumentTest` switches it on for that test only, needs a sign-in (401 without a token), lists all 21 operations the frontend uses, and writes `backend/target/openapi/openapi.json`; the committed copy is `frontend/openapi/openapi.json` (OpenAPI 3.1). Production keeps it off |
| What the snapshot does **not** describe | FACT (S0) | (1) No error responses: the problem+json shape (`type, title, status, detail, code, traceId, errors[]`) is a small **hand-written** type in `src/lib/problem`, the only allowed exception to "types come from the snapshot". (2) Created (201) and no-content (204) answers are listed as 200; the client must not branch on the documented code. (3) Success bodies are listed as `*/*`, but they are JSON. (4) No bearer security scheme; the middleware adds the header. (5) Nullable fields are real nulls: `fullName`, `invitationExpiresAt`, `lastLoginAt` (members), `description` (roles), `tenant` (session and `/me`). Every other response field is always present |
| Backend list endpoints (`/members`, `/roles`, `/pages`) return plain arrays, at most 200 rows | CONFIRMED | Users and Roles tables page and sort on the client; the `DataTable` also supports server mode for later modules |
| Lens servers `contract-lens`, `task-brief`, `verify-lens` were not connected | FACT | Contract checks are done by the generated types compiling against the snapshot and by tests |

## 3. Pre-mortem and material risks
- **Weakest link: refresh-token rotation.** Every `POST /auth/refresh` and `POST /auth/select-tenant` rotates the cookie, and presenting an old one revokes the whole session (backend test `accessToken_afterRefreshTokenReuse_isRefused`). Two browser tabs, or two parallel requests that each get a 401, would each call refresh with the same cookie and sign the person out. Mitigation: one refresh at a time per tab (single-flight) **and** across tabs (Web Locks API `navigator.locks`, with a `BroadcastChannel` to hand the new access token to the other tabs); a test with two simulated tabs (F-6).
- Failure 2: the invitation token leaks (browser history, `Referer`, logs, error reports). Mitigation: the token is read from the URL fragment, the URL is cleaned with `history.replaceState` at once, `Referrer-Policy: no-referrer`, the token is never logged, never put in a query key, never in an error message (F-9).
- Failure 3: the menu shows a page the role cannot use, or hides one it can; or someone treats hiding as security. Mitigation: the menu and route guards follow `GET /me/access`, and the screens still handle 403 from the API (the backend enforces everything) (F-8).
- Failure 4: stale edits. Role matrix and member changes carry a `version`; a 409 must refetch and tell the person, never silently overwrite (F-11, F-12).
- Failure 5: the generated client drifts from the backend. Mitigation: the OpenAPI snapshot is committed, `npm run api:check` fails when the snapshot and the generated types differ, and the later CI step runs it (F-2).
- Hidden requirements noted: session expiry mid-form (keep the form, re-sign-in, no data loss is NOT promised in release 1), double submit (buttons disabled while pending), slow or failing mail (`invitationEmailSent: false` must be shown clearly), a person who belongs to several businesses (choose, then switch).

## 4. ADR reference
ADR-0004 (stack) covers the technology. The browser session rules in section 8 are recorded here; a separate ADR is not needed unless the owner changes the same-origin rule.

## 5. Acceptance criteria
| ID | Criterion (Given / When / Then) | Basis | Verified by | Result |
|---|---|---|---|---|
| F-1 | Given a fresh clone and the committed snapshot, when `npm ci` (owner-approved), `npm run api:gen`, `npm run typecheck`, `npm run lint`, `npm test` and `npm run build` run, then all pass with zero warnings treated as errors where the tool supports it | Confirmed | the commands | PARTIAL (reviewed 16-12-2026): `api:gen`, `lint`, `test`, `build` pass. **`npm run typecheck` is vacuous** (root `tsconfig.json` has `files: []`, so `tsc --noEmit` checks no source) and a real `tsc --noEmit -p tsconfig.app.json` FAILS (DataTable vs `@tanstack/react-table` v9 types, two test files, and `onUnhandledRequest` in `src/test/setup.ts`, which MSW 3 renamed to `onUnhandledFrame`). `format:check` flags `src/app/RouteGuards.tsx`. `npm ci` on a fresh clone not run |
| F-2 | Given the OpenAPI snapshot, when the generated types are out of date, then `npm run api:check` fails; no hand-written type duplicates a generated one (the problem+json error type is the one hand-written exception, because the snapshot has no error responses) | Confirmed | `api:check` | S1 pass 16-12-2026 (`api:check` passes in sync; appending a line to the generated file makes it fail with "out of date", then restored) |
| F-3 | Given valid credentials for a one-business user, when signing in, then the shell opens on the Dashboard and the access token is in memory only (nothing in `localStorage` / `sessionStorage` / cookies written by scripts) | Confirmed | `auth.login.test`, `storage.test` | Pass 16-12-2026 (automated tests, mocked API; real backend is S8) |
| F-4 | Given a user with several businesses, when signing in, then the choose-business page lists them, choosing calls `POST /auth/select-tenant`, and the business switcher in the shell does the same later | Confirmed | `select-business.test` | Pass 16-12-2026 (automated tests, mocked API; real backend is S8) |
| F-5 | Given wrong credentials, a locked account, a throttled address (429 with `Retry-After`) and an account with no active business (403 `NO_ACTIVE_BUSINESS`), then each shows its own clear message and none reveals which of email or password was wrong | Confirmed | `login-errors.test` | Pass 16-12-2026 (automated tests, mocked API; real backend is S8) |
| F-6 | Given an expired access token, when three requests fail with 401 at the same moment, or two tabs do, then exactly one `POST /auth/refresh` is sent, the requests are retried once with the new token, and a failed refresh sends the person to sign in with the page they wanted remembered | Confirmed (risk 1) | `refresh.singleflight.test`, `refresh.crosstab.test` | Pass 16-12-2026 (automated tests, mocked API; real backend is S8) |
| F-7 | Given a page reload, when the app starts, then it asks `POST /auth/refresh` once, shows a loading state (no flash of the sign-in page) and lands on the same route | Confirmed | `bootstrap.test` | Pass 16-12-2026 (automated tests, mocked API; real backend is S8) |
| F-8 | Given `GET /me/access`, then the menu lists only pages with read access, groups follow `GET /pages`, a route without read access shows the 403 page, a button without write access is hidden or disabled, and the Admin sees Users and Roles and access | Confirmed | `access.test`, `nav.test` | PARTIAL 16-12-2026: menu, route guard and 403 pass (`nav.test`, `access.test`, mocked API). "A button without write access is hidden" now passes for Users (`users-page.test`, role with Read only: no Invite button, no role selects, no Actions column; fails if the gating is removed, checked). Roles and access list and matrix now pass too (S6), so F-8 PASS against the mocked API, 16-12-2026 |
| F-9 | Given `/accept-invitation#token=...`, when opened, then the fragment is removed from the address bar immediately, the form asks for a password of 12 to 128 characters with a confirm field, success sends the person to sign in, and every bad token shows the same message (400 `INVALID_INVITATION`) | Confirmed | `accept-invitation.test` | Pass 16-12-2026 (automated tests, mocked API; real backend is S8) |
| F-10 | Given `/join#token=...` for an existing account, when the person is not signed in, then they sign in first and the token survives the sign-in (kept in memory only), then `POST /auth/accept-invitation/signed-in` is called; another account's token shows the generic message | Confirmed | `join.test` | Pass 16-12-2026 (automated tests, mocked API; real backend is S8) |
| F-11 | Given the Admin on Users, then the table shows email, name (blank until joined), role, status, last sign-in and invitation expiry; invite, role change, disable / enable, resend and revoke work through the API; each 409 / 429 code has its own message (`MEMBER_ALREADY_EXISTS`, `MEMBER_VERSION_CONFLICT` refetches, `LAST_ADMIN_REQUIRED`, `INVALID_MEMBER_STATE`, `MEMBER_LIMIT_REACHED`, `INVITATION_LIMIT_REACHED`, `RESEND_TOO_SOON` with the wait time); `invitationEmailSent: false` shows a visible "email not sent" notice; the invitation link is never shown | Confirmed | `users.*.test` | PASS 16-12-2026 against mocked API: `member-rules.test` (9), `users-page.test` (20). Real backend: S8 |
| F-12 | Given the Admin on Roles and access, then roles list with member counts, the system role is read-only, create / clone / rename / delete work, the matrix shows every page grouped with Read and Write switches, Write turns Read on and Read off turns Write off, admin-only pages are locked for ordinary roles, an unsaved-changes bar appears, saving sends `PUT /roles/{id}/access` with the version, and a 409 refetches and says so | Confirmed | `roles.*.test` | PASS 16-12-2026 against mocked API: `matrix-rules.test` (7), `roles-page.test` (18). Also run once in a real browser against the built app with mocked network (sign in, open role, toggle with mouse and Space key, save, mobile width; screenshots read). Real backend: S8 |
| F-13 | Given a non-Admin member, then Users and Roles and access are absent from the menu and their URLs show the 403 page, and no request to them is made | Confirmed | `access.test` | Pass 16-12-2026 (`access.test`: ordinary member sees only Dashboard, `/users` and `/roles/...` show the 403 page, zero requests to members and roles; mocked API) |
| F-14 | Given the real backend running locally, when the owner runs the smoke script (docs in the frontend README), then sign in, choose business, invite, accept, change role, disable and sign out all work end to end | Gate, owner-run | `e2e/smoke.spec.ts` (Playwright, real backend) | Not run |
| F-15 | Given keyboard-only use, then every screen can be used, dialogs trap and return focus, inputs have labels, errors are announced, and colour is never the only signal | Confirmed | Testing Library role queries; manual keyboard pass | Not run |
| F-16 | Given the security rules, then there is no `dangerouslySetInnerHTML`, no secret or token in logs, URLs or query keys, no `any`, no `console.log` left, and a Content-Security-Policy and `Referrer-Policy: no-referrer` are set in `index.html` / the dev server and documented for the production proxy | Confirmed | lint rules, `security.test` (greps the source), review | Not run |

## 6. Non-functional targets (targets only, nothing measured yet)
- Initial JavaScript under about 250 KB gzipped on the sign-in page (routes code-split); to be measured with `vite build` output and reported honestly.
- A list of 200 members renders and sorts without a visible delay on an ordinary laptop (not measured).
- No request on a screen is made twice (TanStack Query keys and `staleTime` set deliberately).

## 7. Options considered
| Option | Detail | Decision |
|---|---|---|
| Access token in `localStorage` | Survives reload, simple | REJECTED: any script on the page can read it |
| Access token in memory, refresh by HttpOnly cookie, bootstrap by refresh | One extra call at start; needs the cross-tab care in risk 1 | **SELECTED** |
| SPA on its own site calling the API cross-site | Easy hosting | REJECTED: the `SameSite=Strict` cookie would not be sent |
| Same origin through a proxy | No CORS, cookie works | **SELECTED** |
| Hand-written API types | Fast start | REJECTED: drift (ADR-0004 requires generation) |
| Generated client from a committed snapshot written by a backend test | Works without a running server, drift is a failing command | **SELECTED** (needs S0) |
| Generated client from a live server | Needs database and `docker compose` | REJECTED for now |
| Build the frontend against the real backend only | No mocks to keep | REJECTED: the backend has never run outside tests |
| Build against MSW mocks generated from the same types, then one owner-run smoke test | Fast, repeatable | **SELECTED** |

## 8. Architecture and flows
**Structure** (doc 06 section 4, only the folders used now): `src/app` (router, providers, guards), `src/components/ui` (shadcn), `src/components/kit`, `src/features/{auth,access,users,roles,dashboard}`, `src/lib/{api,query-keys,problem,permissions}`, `src/styles/tokens.css`, `src/mocks` (MSW handlers typed by the generated types), `e2e/`.

**Session rules**
1. Sign in: `POST /auth/login` (credentials in the body, the cookie is set by the server). The body holds `accessToken`, `tenant`, `tenants`, `tenantSelectionRequired`. If selection is required, the token has no business yet; only `/auth/*` and `/me` work until `POST /auth/select-tenant` `{tenantId}` is done.
2. The access token lives in a module variable inside the auth provider, never in storage. A request layer (`openapi-fetch` middleware) adds `Authorization: Bearer`, and on 401 runs the single-flight refresh once, then retries the request once.
3. Refresh is serialised across tabs with `navigator.locks.request('crm-refresh', ...)`; after a refresh the new access token is broadcast on a `BroadcastChannel`; a tab that waited for the lock first checks whether another tab already refreshed.
4. Start-up: call `POST /auth/refresh`; success restores the session, 401 means "signed out". Nothing renders protected content before this answers.
5. Sign out: `POST /auth/logout`, clear the in-memory token and the query cache, broadcast sign-out to other tabs.
6. Business switch: `POST /auth/select-tenant`, then clear the whole query cache (data of one business must never show in another).
7. Errors: every non-2xx is read as `application/problem+json` (`code`, `title`, `detail`, `traceId`, `errors[]`); the mapper turns `code` into a translated message, shows `traceId` in small text for support, and maps `errors[]` onto form fields. Unknown shapes show a generic message.

**Routes**: `/login`, `/select-business`, `/accept-invitation`, `/join` (public); `/` Dashboard, `/users`, `/roles`, `/roles/$roleId` (guarded); `/forbidden`, `*` not found.

**Backend contract used** (all exist now; the generated types are the source of truth):
| Purpose | Call |
|---|---|
| Sign in / refresh / choose business / sign out | `POST /api/v1/auth/login`, `/refresh`, `/select-tenant`, `/logout` |
| Accept invitation | `POST /api/v1/auth/accept-invitation` `{token, password}` (204); `POST /api/v1/auth/accept-invitation/signed-in` `{token}` (204) |
| Who am I, my rights, page registry | `GET /api/v1/me`, `GET /api/v1/me/access` (`{role, pages: {CODE: {read, write}}}`), `GET /api/v1/pages` (27 pages, groups, `adminOnly`) |
| Users | `GET /api/v1/members`; `POST /members` `{email, fullName, roleId}` (201 `{member, invitationEmailSent}`); `PATCH /members/{id}` `{roleId?, status?, version}`; `POST /members/{id}/resend-invite`; `DELETE /members/{id}/invitation` (204) |
| Roles | `GET/POST /api/v1/roles`; `GET/PATCH/DELETE /roles/{id}`; `POST /roles/{id}/clone`; `PUT /roles/{id}/access` `{version, pages:[{pageCode, read, write}]}` |

## 9. Affected code
New only: the whole `frontend/` folder plus `frontend/README.md` (run, test, smoke script, proxy and CSP notes). One small backend step S0 (below) that I do, not the frontend model. Docs: `AGENTS.md` (run commands, status), doc 06 (as built), this plan.

| # | Step | Owner of the step | Output |
|---|---|---|---|
| S0 | **DONE 16-12-2026.** Backend: `OpenApiDocumentTest` (springdoc on for that test), `OpenApiConfig` (marks every non-nullable response field required and fixes nullable object references), `@Schema(nullable = true)` on the nullable response fields; snapshot copied to `frontend/openapi/openapi.json` (identical to the generated file, checked). The problem+json schema is NOT in the document (see section 2) | Claude (me) | snapshot + backend test |
| S1 | Scaffold: Vite, TS strict, Tailwind v4, shadcn init, ESLint, Prettier, Vitest, MSW, proxy, `api:gen`, `api:check`, `typecheck` scripts | Gemini | F-1, F-2 |
| S2 | Kit and shell: tokens, layout, `DataTable`, `FormField`, dialogs, toast, error mapper, empty states | Gemini | kit tests |
| S3 | Auth: API client, provider, bootstrap, single-flight and cross-tab refresh, login, choose business, accept, join, guards, sign out | Gemini | F-3 to F-7, F-9, F-10 |
| S4 | Access: `/me`, `/me/access`, `/pages`, `useAccess`, menu, 403 | Gemini | F-8, F-13 |
| S5 | Users screen | Gemini | F-11 |
| S6 | Roles and access screen | Gemini | F-12 |
| S7 | Tests complete, accessibility pass, README, smoke script | Gemini | F-14 (script only), F-15, F-16 |
| S8 | Owner-run smoke against the real backend; then `upcraft-code-review` and `upcraft-security-review` of the frontend; docs | Owner + Claude | F-14 result, review report |

## 10. Regression and risk matrix
| Changed item | Dependent | Potential failure | Risk | Test | Result |
|---|---|---|---|---|---|
| S0 springdoc test | backend start-up, the endpoint guard | springdoc adds endpoints (`/v3/api-docs`) that the start-up guard reports as unmarked | Medium | `EndpointAccessGuardTest` plus full `mvn test` | Not run |
| Frontend only otherwise | nothing in `backend/` | none (the frontend model must not edit `backend/`) | Low | `git status` shows no change under `backend/` after S1 to S7 | Not run |

## 11. Rollout and rollback
Nothing is deployed. Rollback is deleting the `frontend/` folder. Production needs a reverse proxy that serves the build and forwards `/api` to the backend on the same host, sets the CSP and `Referrer-Policy`, and uses https (the refresh cookie is `Secure` in production); documented in the README, not built here.

## 12. Implementation checklist
- [ ] Owner confirms or changes the defaults in section 2
- [x] S0 OpenAPI snapshot (Claude), 16-12-2026
- [x] S1 Scaffold and pipeline (built 16-12-2026; reopened after review; review fixes done 16-12-2026: `typecheck` is now `tsc -b` (the old `tsc --noEmit` checked nothing because the root tsconfig has `files: []`) and its 10 hidden errors are fixed (`ColumnVisibilityState`, `columnFilteringFeature` required by global filtering, test typing); MSW 3 option renamed to `onUnhandledFrame: 'error'`; fonts self-hosted through `@fontsource-variable` (CSP allows only `'self'`). Gates: typecheck, lint, format:check, api:check, 26 tests, build all pass. Awaiting owner review before S2)
- [x] S2 Kit and shell (kit and shell were in the earlier work-in-progress commit; reviewed and finished 16-12-2026: the tablet navigation drawer was a plain `div` with no Escape, no focus trap and no focus return (F-15), now a Radix modal `DrawerContent` that returns focus to its opener and closes when the viewport becomes desktop; jsdom `matchMedia` stub in test setup; 8 new tests (4 shell, 4 kit components: EmptyState, PageHeader, ProblemAlert; shell drawer tests fail against the old drawer, checked); checked in a real browser at 1280 and 820 px with mocked API (screenshots read, console clean). Gates: typecheck, lint, format:check, api:check, 34 tests, build pass. Known exception for the F-16 "no any" grep in S7: `DataTableColumnDef` defaults `TValue` to `any` (TanStack column variance), one documented eslint-disable. Not done: `access.test` / `nav.test` (S4), shell with real backend (S8))
- [x] S3 Auth and session (code and tests were in the earlier work-in-progress commit; audited and finished 16-12-2026. Fixed: (1) a 401 that arrives after another request or tab already refreshed no longer triggers a second refresh, it retries with the newer token (new test); (2) a failed logout request was an unhandled promise rejection, now the person is signed out in the browser and told the server did not confirm it (new test); (3) the redirect check accepted `/\host` and tab/newline tricks that browsers read as `//host`, now rejected (new tests). Added `session-expiry.test` (session refused mid-use sends the person to `/login?redirect=` with the token gone). Checked in a real browser: the invitation token is removed from the address bar on load, appears only in the POST body, never in any URL, `localStorage`, `sessionStorage` or cookies. Gates: typecheck, lint, format:check, api:check, 50 tests, build pass. Known and not changed: any non-OK answer to a refresh (including a 5xx or a network error) signs the person out in this tab, the cookie stays valid so a reload recovers; a softer rule for transient errors is a design choice for the owner. Form validation messages in `auth-schemas.ts` are English strings, not i18next keys, which breaks the i18next-from-day-one default; to fix in a later step. No real-backend run yet (S8))
- [x] S4 Access-aware menu (the menu, guard and 403 page already existed; audited and finished 16-12-2026. Fixed: (1) when the rights request itself failed (network, 5xx) the guard showed "Access restricted", which is untrue, now a retryable error and still nothing protected is shown; (2) the 403 page always linked to the Dashboard, a dead end for a role that cannot read it, now it links to the first page the role can open, or says to ask an administrator when there is none; (3) after an ACCESS_DENIED answer the menu and buttons stayed as before, now the rights are reloaded so they follow a role change made by an Admin. Menu logic moved out of `AppShell` into `features/access/navigation.ts` so it is unit tested. Tests: `nav.test` (7), `access.test` (6); four of the six fail against the old code, checked. Gates: typecheck, lint, format:check, api:check, build and all tests pass. Not done: write-button gating (S5, S6); real backend (S8))
- [x] S5 Users screen (16-12-2026: list with search and status filter, invite dialog (zod, server field errors in place), role change, disable / enable and revoke with confirmation, resend, persistent "email not sent" notice, last active Admin locked with a hint, version conflict reloads the list, write controls hidden without write access, roles-load failure disables inviting and role change. The invitation link is never shown. Row actions follow doc 10 §7.1 in `member-rules.ts`; the server stays the authority. 29 new tests; the write-gating and last-Admin tests fail when the behaviour is removed, checked. Test async timeout raised from 1 s to 4 s in `src/test/setup.ts` because whole-app tests now load a heavier lazy chunk and failed intermittently. Not done: real backend (S8); Users screen not yet seen in a browser)
- [x] S6 Roles and access screen (16-12-2026: list at `/roles` with member counts, System badge, search; create, clone, rename (sends version), delete (disabled with a hint while the role has members; server still answers ROLE_IN_USE); matrix at `/roles/{id}` grouped by page group with Read and Write switches, Write turns Read on, Read off turns Write off (`matrix-rules.ts`), admin-only pages locked, system Admin role shown full and read-only, "All read" / "All write" buttons, unsaved-changes bar with Discard and Save, `PUT /roles/{id}/access` sends every page and the version, ROLE_VERSION_CONFLICT reloads the role and says so (the draft is replaced, never forced through), leaving with unsaved edits asks first (router blocker plus browser unload warning), unknown role id shows "Role not found", write controls hidden without write access. Matrix rule tests were first too weak (every grantable page already had Read, so a broken Write-implies-Read still passed); rewritten and checked by breaking each rule in turn, each break now fails a test. **Bug found by the browser check and fixed:** the production build inlined small font files as `data:` URIs, which the page policy `font-src 'self'` blocks (S1's font work; tests cannot see it). Fixed with `build.assetsInlineLimit: 0` in `vite.config.ts`; console is clean after. Gates: typecheck, lint, format:check, api:check, build, 117 tests. Not done: real backend (S8); an Admin cannot yet see which members hold a role from this screen (not in the plan))
- [ ] S7 Tests, accessibility, README
- [ ] S8 Owner smoke test, code review, security review, docs
- [ ] Commit approval (exact commands shown first)

## 13. Not verified yet
Everything above is design. In particular: springdoc on Spring Boot 4 (S0), the backend running outside tests, the Web Locks approach in the browsers the owner uses, and every number in section 6.
