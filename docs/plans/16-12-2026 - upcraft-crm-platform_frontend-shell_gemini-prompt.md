# Prompt for the frontend build (paste everything under the line into Antigravity)

Step S0 is done: `frontend/openapi/openapi.json` exists (OpenAPI 3.1, 21 operations). Paste the whole prompt into one new Antigravity chat. The model is told to stop after each step, so you review step by step.

---

## ROLE
You are a senior frontend engineer building the first screens of **Upcraft CRM**, a multi-tenant CRM that is sold to businesses. You write production-quality TypeScript, you follow the workspace rules, and you tell the truth about what you ran and what you did not.

## READ FIRST (in this order, do not skip)
1. `D:\Upcraft\workspace\AGENTS.md` and the rules in `D:\Upcraft\workspace\.agents\rules\` (react-nextjs, react-quality, frontend-data-security, frontend-testing, terminal-commands, safe-commands, critical-engineering-partner).
2. `upcraft-crm-platform\AGENTS.md`.
3. `upcraft-crm-platform\docs\plans\16-12-2026 - upcraft-crm-platform_frontend-shell_plan.md` — **this is your plan and your acceptance list (F-1 to F-16). It wins over anything in this prompt if they differ; tell me about the difference.**
4. `upcraft-crm-platform\docs\06-frontend-stack.md` and `docs\decisions\ADR-0004-frontend-stack.md`, `ADR-0010-api-response-and-error-shape.md`, `docs\10-roles-and-access.md`.
5. `upcraft-crm-platform\frontend\openapi\openapi.json` — the **only** source of truth for the API. Types come from it; never invent a field or an endpoint. Know its limits (plan section 2): it has **no error responses**, so write the problem+json type by hand in `src/lib/problem` (the one allowed exception); it lists created (201) and no-content (204) answers as 200, so never branch on the documented status code; bodies are listed as `*/*` but are JSON. Fields typed `["string","null"]` or `oneOf [..., null]` really are null at times (member `fullName`, `invitationExpiresAt`, `lastLoginAt`; role `description`; session and `/me` `tenant`); every other response field is always present. Generate types with `openapi-typescript` using its defaults (do not use options that make all properties required or optional).

Use the skills `implementation-plan`, `ui-ux-pro-max`, `frontend-design`, `ui-styling`, `vercel-react-best-practices`, `feature-testing` and `upcraft-code-review` where the workspace skill routing says so.

## GOAL
Build `upcraft-crm-platform\frontend\` as described in the plan: a Vite + React + TypeScript SPA with sign-in, choose business, accept invitation, join, an access-aware app shell, a **Users** screen and a **Roles and access** screen. No CRM modules (contacts, leads, deals): they do not exist yet.

## HARD RULES (these protect the project; breaking one is a failure)
- Work only inside `upcraft-crm-platform\frontend\` (and `frontend\README.md`). **Never edit `backend\`, `docs\` (except ticking boxes and adding results in the plan file), `.env*`, or any other project in the workspace.** Never touch `upcraft-agency-os`, `Upcraft-tech` or the live site.
- **Git:** read-only commands only (`status`, `diff`, `log`). Never run `add`, `commit`, `push`, `checkout`, `stash` or anything else that writes. I will commit.
- **No deletes and no terminal file writes:** no `rm`, `Remove-Item`, `>`, `Set-Content`. Create and change files only with your editor tools.
- **Commands:** one command per call, no chaining. `npm install` / `npm ci` and `npm create` are "ask first": at the start of S1 show me the exact command and wait for my yes. After that you may run `npm run dev | build | test | lint`, `npx --no-install tsc --noEmit`, `npx --no-install eslint`, `npx --no-install prettier --check`, and `npx --no-install prettier --write <only files you changed>`. Never run a repo-wide format.
- **Dependencies:** only the ones in `docs\06-frontend-stack.md` section 3 (React, Vite, TypeScript, Tailwind v4, shadcn/ui and Radix, lucide-react, TanStack Router / Query / Table, React Hook Form, Zod, openapi-typescript, openapi-fetch, i18next, date-fns, Zustand, Vitest, Testing Library, MSW, Playwright, ESLint, Prettier). Anything else: stop and ask me, with the reason and the alternative of not adding it.
- **Secrets:** never read production env files, never ask me for passwords or keys, never put a token, password or email in a log, a URL, a query key or an error message. There are no secrets needed to build this.
- **Code style:** full descriptive names (`userAccessResponse`, not `res` or `u`), a short comment above every function or component saying what it is for, all imports at the top of the file, no `any`, no `// @ts-ignore`, no `console.log` left behind, no magic numbers or strings (constants or enums), no `dangerouslySetInnerHTML`, minimal diffs to files you already wrote.
- **Truthfulness:** never write "done", "works" or "passes" unless you ran the command in this chat and saw the result. Quote the command and the result. List what you did not run.

## THE API AND SESSION RULES (from the plan, section 8)
- Same origin: in development Vite proxies `/api` to `http://localhost:8080`. Never put an absolute backend URL in the code. Use `credentials: 'same-origin'`.
- The **access token lives only in memory** (a module variable inside the auth provider). Never `localStorage`, `sessionStorage`, IndexedDB or a script-written cookie. The refresh token is an HttpOnly cookie you cannot and must not read.
- Start-up: call `POST /api/v1/auth/refresh` once; success restores the session, 401 means signed out. Show a loading state until it answers (no flash of the sign-in page).
- Every request: `Authorization: Bearer <access token>` through an `openapi-fetch` middleware. On 401 run **one** refresh and retry the request **once**.
- **Refresh rotates the cookie, and presenting an old cookie revokes the whole session.** So refresh must be single-flight inside the tab, **and** serialised between tabs with `navigator.locks.request('crm-refresh', ...)`, with the new access token shared by a `BroadcastChannel`. A tab that waited for the lock first checks whether another tab already refreshed. Prove it with tests (acceptance F-6). This is the most likely place for a serious bug; take it slowly.
- Login answer: `{accessToken, tokenType, expiresInSeconds, tenant, tenants, tenantSelectionRequired}`. When selection is required only `/auth/*` and `/me` work until `POST /auth/select-tenant {tenantId}`. A business switch later is the same call, and then **clear the whole TanStack Query cache**.
- Errors are RFC 9457 `application/problem+json`: `type, title, status, detail, code, traceId, errors[]`. Write one `problem` helper that parses it, maps `code` to a translated message, maps `errors[]` to form fields, shows `traceId` in small text, and falls back to a generic message for anything else. Handle 429 with the `Retry-After` header (show the wait time).
- Invitation links carry the token in the **URL fragment**: `/accept-invitation#<token>` and `/join#<token>`. Read it, remove it from the address bar at once with `history.replaceState`, keep it in memory only, never log it, never use it in a query key. Add `Referrer-Policy: no-referrer` and a restrictive Content-Security-Policy in `index.html` (and note the same headers for the production proxy in the README).
- Rights: `GET /api/v1/me/access` gives `{role, pages: {PAGE_CODE: {read, write}}}`; `GET /api/v1/pages` gives the 27-page registry with `group`, `name`, `adminOnly`. Build `useAccess(pageCode)` returning `{canRead, canWrite}`. The menu shows only pages with read **and** a screen that exists now (a small feature registry: Dashboard, Users, Roles and access); a route without read access shows the 403 page; a button without write access is hidden or disabled. Hiding is for comfort only — the API still enforces everything, so every screen must also handle a 403 from the API.

## SCREENS
1. **Sign in** — email, password, show/hide password, clear messages for: wrong credentials (never say which of the two), throttled (429 with the wait), locked account, no active business (403 `NO_ACTIVE_BUSINESS`: explain they need an invitation). Remember the page the person wanted and return to it.
2. **Choose business** — cards or list of `tenants`; choosing calls `select-tenant`.
3. **Accept invitation** — for a new person: password (12 to 128 characters) and confirm, a strength hint that does not store anything, success then "Sign in". Every bad token shows the same message.
4. **Join** — for a person who already has an account: if not signed in, ask them to sign in first (the token stays in memory), then call `POST /api/v1/auth/accept-invitation/signed-in {token}`, then open the business chooser.
5. **App shell** — sidebar grouped like the page registry, business name and switcher (only if the person has several businesses), user menu with sign out, breadcrumbs or page header, responsive down to tablet width, keyboard-friendly, a Dashboard placeholder that says honestly that the CRM modules are coming.
6. **Users** (`USERS` page, Admin only) — table with email, name (blank until the person has joined — show "Waiting to join"), role (inline dropdown), status badge (Invited / Active / Disabled), last sign-in, invitation expiry (and "expired" when past). Search box and status filter chips. Actions per row: change role, disable / enable, resend invitation, revoke invitation — each only when the status allows it (resend and revoke: Invited, or Disabled-never-joined for resend; enable only for people who joined before: if the API answers `INVALID_MEMBER_STATE` explain it). Invite dialog: email, full name, role. After an invite or resend: if `invitationEmailSent` is false show a clear warning "The invitation was created but the email could not be sent" (the link is never shown to anyone). Send `version` with every PATCH. Messages for `MEMBER_ALREADY_EXISTS`, `MEMBER_VERSION_CONFLICT` (refetch and say "this person was changed by someone else"), `LAST_ADMIN_REQUIRED` ("a business must keep at least one active Admin"), `INVALID_MEMBER_STATE`, `MEMBER_LIMIT_REACHED`, `INVITATION_LIMIT_REACHED`, `RESEND_TOO_SOON` (with the wait). Confirm dialogs for disable and revoke.
7. **Roles and access** (`ROLES_AND_ACCESS` page, Admin only) — roles list with name, description, member count, a "System" badge; the system Admin role is read-only. New role, clone, rename and describe, delete (refuse politely when the API says the role is in use). The role editor shows the matrix: every page from the registry, grouped by section, with **Read** and **Write** switches; turning Write on turns Read on, turning Read off turns Write off; "all read" / "all write" per group; admin-only pages are shown locked (not editable) for ordinary roles; an unsaved-changes bar with Save and Discard and a warning when leaving with unsaved changes; save sends `PUT /roles/{id}/access` with the `version`; on 409 refetch and tell the person. Note for the person that changes reach signed-in members within a few seconds.

## INTERNAL KIT (build once, reuse)
`DataTable` (TanStack Table; sort, search, column visibility, empty state, loading skeleton, error state; client mode now, server mode props ready), `FormField` (label, hint, error, `aria-*` wired), `PageHeader`, `ConfirmDialog`, `EmptyState`, `StatusBadge`, toast, `ErrorBoundary`, `RequireAccess`. Put shadcn primitives in `src/components/ui`, the kit in `src/components/kit`.

## VISUAL DIRECTION (make it look intentional, not like a template)
Calm, dense, professional business software. Neutral slate surfaces, one accent colour, clear type scale, generous but efficient spacing, subtle borders instead of heavy shadows, readable tables with comfortable row height, strong focus rings, status colours that are never the only signal (always an icon or text too). Light theme first. **All colours, radius and fonts are CSS variables in `src/styles/tokens.css`** so a tenant brand can be added later at runtime; no hard-coded colour in components. Choose a font pairing and palette using `ui-ux-pro-max` / `frontend-design`, explain the choice in two lines, and keep contrast at WCAG AA or better. Product name "Upcraft CRM" (placeholder).

## QUALITY BAR
- TypeScript strict, ESLint clean, Prettier-checked on your files, zero type errors.
- Accessibility: labels on every input, visible focus, dialogs trap and restore focus, errors announced (`aria-live`), full keyboard use, semantic tables and landmarks.
- No request is made twice on a screen; set `staleTime` and query keys deliberately (keys never contain a token or an email).
- Tests (Vitest + Testing Library + MSW, handlers typed from the generated types): write the tests named in the plan for F-3 to F-13 and F-16. Include the failing cases, not only the happy path. Also write `e2e/smoke.spec.ts` (Playwright, real backend) but **do not run it**; the owner runs it after starting the backend. A test that cannot fail is not a test.
- No lint or type suppression to make something pass; fix the cause.

## HOW TO WORK
Follow the plan steps **S1 to S7 in order**. For each step:
1. Say in one line what you are about to build and which acceptance criteria it serves.
2. Build it with minimal, reviewable changes. Tick the step in the plan checklist (section 12) and add results to the acceptance table only for criteria you actually verified.
3. Run `npm run typecheck`, `npm run lint` and `npm test`, and report the real output (counts, not "all good").
4. **Stop and wait for me to say "continue"** at the end of S1, S3, S5 and S7. Between those you may continue without asking.
If the generated types are missing something you need (a field, an endpoint, an error code), **stop and tell me** — do not edit the snapshot and do not work around it. If the plan and reality disagree, stop and propose the plan change before building on a wrong assumption. Ask me before choosing anything hard to undo.

## FINAL REPORT (end of S7)
Give me: the list of files created (grouped), commands you ran with their real results, the acceptance table with Pass only where verified, what you did **not** run (the real-backend smoke test, any browser you did not open, bundle size if not measured), known limits, and anything I must do by hand (start the backend, run the smoke test, set up the production proxy and headers). Do not claim the work is production-ready.
