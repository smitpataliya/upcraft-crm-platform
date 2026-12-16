# Upcraft CRM Platform: frontend

The web app of the Upcraft CRM Platform: sign in, choose a business, the access-aware menu, the Users screen and the Roles and access screen. It talks to the Spring Boot API in `../backend` and to nothing else.

Built with Vite, React 19, TypeScript (strict), Tailwind v4, Radix-based components in `src/components/ui`, TanStack Router / Query / Table, React Hook Form + Zod, i18next (English only), Vitest + Testing Library + MSW, and Playwright for the smoke test. The design and the build plan are in `../docs/plans/16-12-2026 - upcraft-crm-platform_frontend-shell_plan.md`.

## What is built (and what is not)

Built: sign in, choose business, accept invitation (new account), join (existing account), the shell and menu that follow the signed-in person's rights, a 403 page, Users (invite, change role, disable, enable, resend, revoke), Roles and access (create, clone, rename, delete, permission matrix).

Not built: the CRM modules (Contacts, Inquiries, Leads, Deals, Tickets, templates, master data) and everything the backend has not built yet. The menu only shows pages that have a screen here **and** that the person may read.

## Requirements

- Node.js LTS (22 or newer) and npm.
- To use the real backend: the backend running on `http://localhost:8080` (see `../AGENTS.md`, section 3). The frontend is developed and tested against mocks, so the backend is optional for everything except the smoke test.

## Everyday commands

Run in `frontend/`.

| Command                | What it does                                                                         |
| ---------------------- | ------------------------------------------------------------------------------------ |
| `npm ci`               | Installs the exact versions in `package-lock.json`                                   |
| `npm run dev`          | Dev server on http://localhost:5173, proxies `/api` to http://localhost:8080         |
| `npm run typecheck`    | `tsc -b` over the app, the tests and the e2e files                                   |
| `npm run lint`         | ESLint, zero warnings allowed (includes accessibility rules, `no-console`, no `any`) |
| `npm run format:check` | Prettier check                                                                       |
| `npm test`             | All unit and screen tests (Vitest, jsdom, MSW mocks)                                 |
| `npm run build`        | Production build into `dist/`                                                        |
| `npm run api:check`    | Fails if the generated API types are out of date with `openapi/openapi.json`         |
| `npm run api:gen`      | Regenerates `src/lib/api/schema.generated.ts` from the snapshot                      |
| `npm run smoke`        | The owner-run smoke test against the real backend (see below)                        |

All of `typecheck`, `lint`, `format:check`, `api:check`, `test` and `build` must pass before a commit.

## API types

Types come from the backend's OpenAPI document, never by hand. The snapshot `openapi/openapi.json` is produced by the backend test `OpenApiDocumentTest`; copy it here when the backend API changes, then run `npm run api:gen`, `npm run typecheck` and `npm test`. The error shape (RFC 9457 problem+json with `code`, `traceId`, field `errors`) is the one hand-written type, because the snapshot has no error responses.

## How it is organised

```
src/app/           shell, router, route guards, 403 and 404 pages
src/components/    ui/ (Radix-based primitives), kit/ (DataTable, FormField, dialogs, toasts, ...)
src/features/      auth, access, users, roles, dashboard (each: api, hooks, pages, __tests__)
src/lib/           API client, error mapping, query keys, helpers
src/locales/       en.json: every visible string
src/mocks/         MSW handlers and fixtures used by the tests
src/test/          test setup, security, accessibility and storage checks
e2e/               smoke test (real backend)
```

Every visible string is in `src/locales/en.json`. Server errors are shown by their stable `code`, not by the server's text. The one exception is a per-field validation message (the `errors` list of a problem answer): it has no code of its own, so it is shown under its field as the server wrote it, in place of the general alert, never both. Only fields the form knows are shown.

## Session and security rules

- The access token lives in memory only. Nothing is written to `localStorage`, `sessionStorage` or cookies by scripts. The refresh token is an HttpOnly cookie set by the backend; on reload the app asks `POST /api/v1/auth/refresh` once.
- One refresh at a time, even across tabs (Web Locks plus BroadcastChannel). A failed refresh sends the person to sign in and remembers the page they wanted.
- Invitation tokens are read from the URL fragment, removed from the address bar at once, held in memory, and sent only in the request body. They are never in a query string, a log or a query key.
- The menu and buttons follow `GET /me/access`, but that is convenience, not security: the backend enforces every right and the screens handle its 403.
- `src/test/security.test.ts` fails the build if the source gains `dangerouslySetInnerHTML`, `console.*`, browser storage, `any` (one documented exception in `data-table-utils.ts`), or loses the Content-Security-Policy.

## Production hosting (not built here)

The app must be served from the **same origin** as the API. The refresh cookie is `SameSite=Strict`, so a separate site calling the API would never send it. Use a reverse proxy that:

1. serves the files in `dist/` (single-page fallback to `index.html`),
2. forwards `/api` to the backend on the same host name,
3. uses https (the cookie is `Secure` in production),
4. sets these headers on every response: `Content-Security-Policy` as in `index.html` (`default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self'; connect-src 'self'; object-src 'none'; base-uri 'self'; form-action 'self'`), `Referrer-Policy: no-referrer`, `X-Content-Type-Options: nosniff`, and a frame policy: `Content-Security-Policy: frame-ancestors 'none'` (it can only be set as a header, not in the meta tag) plus `X-Frame-Options: DENY` for old browsers. The Vite dev and preview servers already send `X-Frame-Options: DENY`; the production proxy must send both.

`index.html` also carries the policy and a no-referrer meta tag, so the page is protected even without the proxy headers. The build does not inline fonts or other assets (`assetsInlineLimit: 0`), because a `data:` URI is not `'self'` and the policy would block it.

## Accessibility

Targets: keyboard-only use of every screen, dialogs that trap and return focus, labelled inputs, announced errors, colour never the only signal. Checked by `src/test/a11y.test.tsx` (axe-core on every screen and open dialogs, in jsdom, so without colour contrast), `src/components/kit/__tests__/dialog-focus.test.tsx`, the ESLint `jsx-a11y` rules, and a manual pass in a real browser (axe including colour contrast, keyboard-only dialogs, skip link, focus ring). Repeat the browser pass when a screen changes in layout or colour.

## Smoke test (owner-run, real backend)

This is the only check that uses the real backend. It was run once against the real backend on 16-12-2026 by Claude (6 of 6 steps, see "What the real run showed" below), on a local PostgreSQL 16 instead of Docker and with a local mail catcher. **The owner should still run it on the owner's own set-up** (Docker database, real mail settings).

What it does: signs in as the Admin, chooses the business, checks no token is in browser storage, reloads, invites a person, changes their role, resends and revokes the invitation, opens Roles and access and a matrix, and signs out. If you give it an invitation link it also accepts that invitation, signs the new member in, then as Admin changes the member's role, disables them (and checks they cannot sign in), enables them again.

Before the first run, sign in as the Admin and create at least two roles besides Admin (for example Manager and User) on the Roles and access screen; the test needs two non-Admin roles to change between. A new role starts with no page access, so a member in it lands on "Access restricted" after signing in; the test expects that.

### 1. Start the backend

Follow `../AGENTS.md` section 3 (database with `docker compose up -d`, then the backend with `CRM_JWT_SECRET` and the database variables in the git-ignored `.env`). For local work set the invitation pages to the dev server in `.env`:

```
CRM_INVITATION_ACCEPT_URL=http://localhost:5173/accept-invitation
CRM_INVITATION_JOIN_URL=http://localhost:5173/join
```

Create a business and its Admin with the provisioning command (it prints the invitation link once; open it, set the Admin password). Use a throwaway business: the test creates and removes members in it.

### 2. Run it

Passwords are read from the environment and never printed; if a step fails, passwords and the invitation link are replaced with `***` in the failure output. Put them in your shell, not in a file in the repository.

```bash
cd frontend
npx playwright install chromium
SMOKE_ADMIN_EMAIL=admin@example.test SMOKE_ADMIN_PASSWORD='the-admin-password' npm run smoke
```

`npm run smoke` starts the dev server itself if it is not running. Optional settings:

| Variable                                     | Meaning                                                                         |
| -------------------------------------------- | ------------------------------------------------------------------------------- |
| `SMOKE_BUSINESS_NAME`                        | Which business to open if the Admin belongs to several (default: the first)     |
| `SMOKE_BASE_URL`                             | Test an already running or deployed frontend instead of starting the dev server |
| `SMOKE_BROWSER_PATH`                         | Use an installed Chrome / Chromium instead of the one Playwright downloads      |
| `SMOKE_ACCEPT_LINK` and `SMOKE_MEMBER_EMAIL` | Also run accept, role change, disable and enable (below)                        |

### 3. The accept step needs a real invitation link

The API never returns an invitation link (it is emailed), and email is off by default, so the test cannot create one itself. To run the accept step:

1. Turn invitation email on in `.env` (`CRM_MAIL_ENABLED=true` and the SMTP settings; the password only in your `.env`) and invite an address you can read, from the Users screen, **or** use the provisioning command's re-invite for a business whose Admin you want to reset.
2. Copy the link from the email.
3. Run with both variables (the link is single-use, so each run needs a fresh one):

```bash
SMOKE_ADMIN_EMAIL=... SMOKE_ADMIN_PASSWORD=... \
SMOKE_ACCEPT_LINK='http://localhost:5173/accept-invitation#token=...' \
SMOKE_MEMBER_EMAIL=the.invited@address npm run smoke
```

Without them that one test is reported as skipped, which is expected, not a pass.

Traces, videos and screenshots are switched off because they would record the typed passwords. If a step fails, the console message names the step and the element it was waiting for.

### What the real run showed (16-12-2026)

- Passed: sign in, no token in storage, reload keeps the session (the refresh cookie works through the dev proxy), invite, role change, resend, revoke, Roles and access matrix, accept invitation, member sign-in, role change, disable (a disabled member cannot sign in), enable, sign out. Also checked by hand: wrong password and unknown email show the same message; disabling the last active Admin through the API answers 409 `LAST_ADMIN_REQUIRED`.
- Found and fixed: revoking an invitation does **not** remove the member; the backend turns them into Disabled (ADR-0013). The mock and the smoke spec assumed the row disappears. Now both expect a Disabled row with Resend offered and no Enable.
- Found and fixed in the spec: the role change picked the Admin role, which made the test member a second Admin and hid the last-Admin lock; the spec now skips Admin.
- Not covered: the join page (existing account accepting an invitation in a second business), choosing between several businesses, throttling (429), an expired access token during real use.

## Known limits

- English only; one language file.
- Any failed refresh (including a network or 5xx error) signs the tab out. Stricter than needed and deliberate for now.
- Validation messages on the sign-in and accept-invitation forms are still plain English strings in `auth-schemas.ts`, not in `en.json`.
- The Roles screen does not list which members hold a role.
- `style-src` keeps `'unsafe-inline'`. Narrowing it to `style-src-attr` was tried in a real browser (16-12-2026) and blocks style elements that the UI libraries inject at run time, so it stays until those are replaced.
- The browser console shows one blocked `eval` under this policy: the form-validation library probes whether it may compile validators, is refused, and falls back to its normal path. Harmless; the policy deliberately has no `unsafe-eval`.
- Over plain `http` on a LAN address the app starts (ids fall back to `getRandomValues`), but Web Locks are missing there, so two tabs may refresh the session at the same time. Use https or localhost for real use.
