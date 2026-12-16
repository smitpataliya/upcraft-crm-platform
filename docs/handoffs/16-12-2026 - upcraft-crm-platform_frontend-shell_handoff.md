# Handoff: frontend shell, 16-12-2026

Branch `feat/development` (pushed, last commit `bca6904`). Module page: `docs/modules/frontend-shell.md`. Plan and results per criterion: `docs/plans/16-12-2026 - upcraft-crm-platform_frontend-shell_plan.md`. Review report: `docs/plans/16-12-2026 - upcraft-crm-platform_frontend-shell_review.md` (9 findings, all fixed; 9b examined and kept).

## Where things stand

S0 to S7 are built, tested and pushed. S8 is done except the owner's smoke test: the code review and the security review were run and every finding fixed, and the final docs are written. `backend/` was not changed by this work.

## Smoke test result (16-12-2026, run by Claude)

Run once against the real backend: 6 of 6 steps pass (sign in, reload, invite / role change / resend / revoke, Roles matrix, accept / member sign-in / role change / disable / enable, sign out). Set-up was not the owner's: the backend jar on a local PostgreSQL 16.15 (the container has no Docker) and a local mail catcher with STARTTLS and login switched off by environment overrides, so the Docker init script, the real SMTP settings and the TLS mail path are still unproven. Findings: revoke leaves the member Disabled (frontend mock, test and spec corrected); the smoke spec made the test member a second Admin (fixed); **the provisioning command prints its link but the process does not exit** (a non-daemon thread `pool-2-thread-1` keeps the JVM alive; backend, not changed here, suggested as a separate task). Details: `frontend/README.md`, "What the real run showed".

## What the owner has to do (the F-14 gate, on the owner's own set-up)

1. Start the database and the backend as in `AGENTS.md` section 3 (`docker compose up -d` needs the owner's approval each time and has never been run; the init script `docker/postgres/init/01-roles-and-database.sh` is unverified).
2. Set `CRM_INVITATION_ACCEPT_URL=http://localhost:5173/accept-invitation` and `CRM_INVITATION_JOIN_URL=http://localhost:5173/join` in the git-ignored `.env`.
3. Create a throwaway business and its Admin with the provisioning command; open the printed link and set the Admin password.
4. In `frontend/`, set `SMOKE_ADMIN_EMAIL` and `SMOKE_ADMIN_PASSWORD` in the shell (optional: `SMOKE_BUSINESS_NAME`; for the accept step also `SMOKE_ACCEPT_LINK` and `SMOKE_MEMBER_EMAIL` from a fresh invitation created for a new person) and run `npm run smoke`. Full steps: `frontend/README.md`, "Smoke test".
5. Tell Claude the result, or paste the failure output (passwords and the link are masked in it). Record it in F-14 of the plan and tick the S8 box.

Not covered by any run so far: the join page (existing account), several businesses, 429 `Retry-After`, an expired access token in real use. Before the run, create two roles besides Admin (the test needs them; see the README).

## Decisions waiting for the owner

- Whether a transient refresh failure (network, 5xx) should keep the person signed in instead of signing the tab out (today: signs out, the cookie stays valid so a reload recovers).
- Move the sign-in and accept form messages from `auth-schemas.ts` into `en.json` (breaks the "strings through i18next" rule today; small change).
- Commit and PR approval: all work is on `feat/development`; no pull request was opened.

## Suggested next steps (not started)

- The first CRM module on this shell (Contacts, then Inquiry), which also needs the backend module; reuse `DataTable`, `FormField`, `ConfirmDialog` and the `@RequiresAccess` page registry.
- A list of members per role on the Roles screen (needs a backend field or endpoint).
- CI workflow running the six gates (Phase 0 item).
- Browser checks still open: screen reader, Firefox, Safari, 400% zoom.

## Things to know before touching the code

- `npm run typecheck` is `tsc -b` over app, tests and e2e; the old `--noEmit` form checked nothing.
- The API types are generated from `frontend/openapi/openapi.json`, which comes from the backend test `OpenApiDocumentTest`; when the backend API changes, copy the new snapshot and run `npm run api:gen`.
- Tests use MSW with `onUnhandledFrame: 'error'`, so a new request needs a handler; the async test timeout is 4 s because the lazy pages are heavy.
- Never put credentials in the repository, logs, traces or chat; the smoke config switches traces, video and screenshots off for that reason.
- Pushing: only the exact permitted command was used this session; commits end with the attribution lines in the session reminder.
