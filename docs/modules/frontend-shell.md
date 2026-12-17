# Module: Frontend shell (`frontend/`)

Written 16-12-2026 (S8 final docs). Plan: `docs/plans/16-12-2026 - upcraft-crm-platform_frontend-shell_plan.md`. Review: `docs/plans/16-12-2026 - upcraft-crm-platform_frontend-shell_review.md`. How to run and test it: `frontend/README.md` (that file is the source for commands; this page is the map).

## What it is

The first usable web app of the platform: a Vite single-page app that talks only to the Spring Boot API in `backend/`. A person opens an invitation link, sets a password, signs in, and gets a shell whose menu follows their role. The Admin manages Users and Roles and access.

## Screens and routes

| Route | Screen | Who |
|---|---|---|
| `/login` | Sign in (email, password, 401 / 403 / 429 messages by code) | public |
| `/select-business` | Choose a business when the account has several | signed in |
| `/accept-invitation#token=…` | New person sets a password (12 to 128 characters) | public |
| `/join#token=…` | Existing person signs in, then accepts | public, then signed in |
| `/` | Dashboard placeholder | needs Read on Dashboard |
| `/users` | Users: list, search, status filter, invite, change role, disable / enable, resend, revoke | needs Read (buttons need Write) |
| `/roles`, `/roles/{roleId}` | Roles and access: list, create, clone, rename, delete, Read / Write matrix | needs Read (buttons need Write) |
| `/forbidden` | 403 page, links to the first page the role can open | any |

Not built: every CRM module, password reset, tenant branding, settings. The menu shows a page only if a screen exists here **and** the person may read it.

## Folder map (`frontend/src`)

| Folder | Holds |
|---|---|
| `app/` | router, route guards, `AppShell` (menu, business switcher, user menu, drawer), providers |
| `features/auth/` | session (`auth-session.ts`), sign-in, accept, join, choose business, `useSignOut`, password strength, invitation fragment reader |
| `features/access/` | `GET /me/access` and `GET /pages` hooks; `navigation.ts` builds the menu from them |
| `features/users/` | Users screen, invite dialog, `member-rules.ts` (which actions a row allows) |
| `features/roles/` | Roles list, role detail matrix, `matrix-rules.ts` (Write implies Read, Read off clears Write, admin-only pages locked) |
| `components/ui/` | Radix-based primitives (button, dialog, switch, select...) |
| `components/kit/` | `DataTable`, `FormField`, `ConfirmDialog`, `EmptyState`, `PageHeader`, `ProblemAlert`, toast, error boundary |
| `lib/` | API client, problem+json mapping (`problem.ts`), query client, redirect safety, formatting |
| `locales/en.json` | every visible string (English only) |
| `mocks/`, `test/` | MSW handlers and fixtures, test setup and helpers |
| `e2e/` | owner-run smoke test (`smoke.spec.ts`, `support.ts`) |
| `openapi/openapi.json` | committed API snapshot; types are generated from it |

## Rules the code keeps (and the test that checks them)

- **Session**: the access token lives in memory only. The refresh token is an HttpOnly cookie (`SameSite=Strict`), so the app and the API must share one origin. Reload asks `POST /auth/refresh` once. One refresh at a time per tab and across tabs (Web Locks + BroadcastChannel). Any failed or refused refresh signs the tab out, clears the query cache and sends the person to sign in with the wanted page remembered. Tests: `refresh.*`, `bootstrap`, `session-expiry`, `storage`.
- **Tenant switch / sign-out** clears the whole query cache, so one business's data never shows under another.
- **Invitation tokens** come from the URL fragment, are removed from the address bar at once, stay in memory, and go only in a request body. A malformed fragment counts as "no token". Tests: `accept-invitation`, `join`, `invitation-fragment`.
- **Access**: the menu and buttons follow `GET /me/access`; this is convenience only, the backend enforces every right. After an `ACCESS_DENIED` answer the rights are reloaded. Tests: `nav`, `access`.
- **Errors**: shown by the stable `code` (messages in `en.json`); only per-field validation text comes from the server, shown once under its field. Retries: queries retry once for network errors and 5xx, never for 4xx; mutations never retry.
- **Security headers**: CSP and no-referrer in `index.html`; dev and preview servers send `X-Frame-Options: DENY`; the production proxy must send the headers listed in the README. `src/test/security.test.ts` fails the build on `dangerouslySetInnerHTML`, `console.*`, browser storage, `any` (one documented exception) or a missing CSP.
- **Accessibility**: keyboard use of every screen, dialogs trap and return focus, labelled inputs, announced errors. Tests: `a11y.test.tsx` (axe in jsdom), `dialog-focus.test.tsx`; one manual pass in a real browser including colour contrast.

## Quality state at the last push (`bca6904`)

typecheck, lint (zero warnings), format check, `api:check` and build pass; 157 tests in 30 files pass (run twice); fresh-clone check passed at `58cfe75`; `npm audit` 0 vulnerabilities at that time; entry JavaScript 224 KB gzipped (target about 250), pages load on demand. Backend untouched since S0.

## Not done / not verified

- **The smoke test (F-14) passed 6 of 6 against the real backend on 16-12-2026, run by Claude on a local PostgreSQL and a local mail catcher; the owner's run on the Docker database and real mail settings is still to do.** Not covered: join, several businesses, 429, expired token. The accept step needs a real invitation link: the API never returns one, it is emailed.
- Backend finding from that run (not changed): the provisioning command prints the link but the process does not exit. Fixed on the backend 16-12-2026: Spring Modulith Moments started a non-daemon scheduler thread; see AGENTS.md section 3.
- Not checked: screen readers, Firefox, Safari, 400% zoom. Colour contrast was checked in Chromium only.
- Known limits (all in the README): English only; validation messages in `auth-schemas.ts` are plain English strings, not in `en.json`; the Roles screen does not list members of a role; `style-src` keeps `'unsafe-inline'` (narrowing was tried and breaks injected style elements); one harmless blocked `eval` probe in the console; plain http on a LAN address works but has no cross-tab refresh lock.
- Any refresh failure signs the tab out, even a transient network error. Deliberate for now; a softer rule is the owner's design choice.
