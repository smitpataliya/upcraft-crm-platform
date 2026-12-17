# Handoff: Frontend shell S1-S3 (scaffold, kit, auth & session)
Date: 2026-12-16 10:42   Project: upcraft-crm-platform   Branch: feat/development   PR: none

## Goal
Build `frontend/` for Upcraft CRM per `docs/plans/16-12-2026 - upcraft-crm-platform_frontend-shell_plan.md` (S1-S7, F-1 to F-16).

## Done
- S1 complete & ticked in plan: Vite, TS strict, Tailwind v4, ESLint (`--max-warnings=0`), Prettier, Vitest/MSW, `/api` proxy, CSP/Referrer headers, `api:gen`/`api:check` (files: `frontend/package.json`, `frontend/vite.config.ts`, `frontend/scripts/check-api-types.mjs`, `frontend/src/lib/api/schema.generated.ts`, `frontend/src/styles/tokens.css`).
- S2 kit & shell built: tokens, i18n, RFC 9457 `problem` helper, query keys, shadcn Radix UI primitives (`src/components/ui/*`), kit (`DataTable` on TanStack Table v9, `FormField`, `PageHeader`, `EmptyState`, `StatusBadge`, `ConfirmDialog`, `ProblemAlert`, `ToastViewport`, `ErrorBoundary`, `RequireAccess`), `AppShell`, `DashboardPage`, `ForbiddenPage`, `NotFoundPage`, `kit.test.tsx`.
- S3 auth & session built: in-memory token & Web Locks + BroadcastChannel cross-tab single-flight refresh (`src/features/auth/auth-session.ts`), `openapi-fetch` client, `AuthProvider`, `LoginPage`, `SelectBusinessPage`, `AcceptInvitationPage`, `JoinPage`, `RouteGuards`, `router.tsx`, plus tests for F-3 to F-7, F-9, F-10 (`src/features/auth/__tests__/*`).

## Not done
- Plan checklist ticks & acceptance table updates for S2 and S3 (F-3 to F-7, F-9, F-10); S3 review checkpoint with owner.
- Formatting `src/app/RouteGuards.tsx` and re-running `typecheck`, `lint`, `build` after the last `RouteGuards.tsx` edit.
- S4 (Access-aware menu & `access.test` / `nav.test`), S5 (Users screen), S6 (Roles and access screen), S7 (security/a11y tests, README, `e2e/smoke.spec.ts`).

## Decisions (and why)
- Pinned `eslint@^9` and `typescript@^5` in `frontend/package.json`: needed for `eslint-plugin-jsx-a11y` and `openapi-typescript@7.13.0` peer ranges. Rejected: `--legacy-peer-deps`.
- Used TanStack Table v9 native `useTable` (`tableFeatures`) in `DataTable`: installed `@tanstack/react-table` is v9 (`getCoreRowModel` is deprecated). Rejected: `@tanstack/react-table/legacy`.
- Used `window.location.origin` as `openapi-fetch` `baseUrl` and `resolveSameOriginInput`: keeps same-origin requests while avoiding Node `new Request('/api/...')` `ERR_INVALID_URL` in JSDOM/MSW.
- ESLint uses explicit `rules-of-hooks` + `exhaustive-deps` instead of `react-hooks/recommended` React Compiler rules (false positives on `useReactTable`).

## Files changed
- `docs/plans/16-12-2026 - upcraft-crm-platform_frontend-shell_plan.md` - ticked S1 and recorded S1 partial F-1/F-2 results.
- `frontend/` (untracked) - S1 config/OpenAPI types, S2 UI/kit/shell, S3 auth/session/routes/MSW/tests (`26` tests across `11` files).

## Verification
- After last edit (`RouteGuards.tsx`): `npm --prefix upcraft-crm-platform/frontend test` -> 11 files, 26 tests passed; `format:check` -> 1 warning in `src/app/RouteGuards.tsx`.
- Before last edit: `api:gen`, `api:check`, `typecheck`, `lint` (`--max-warnings=0`) passed; `build` passed in S1 only (`219.44 kB` JS / `68.68 kB` gzip). `e2e/smoke.spec.ts` not written/run.

## Open problems
- `src/app/RouteGuards.tsx` needs Prettier formatting and final `typecheck`/`lint`/`build` confirmation before closing S3.
- `backend/` (`AuthServiceImpl.java`) returns `401 INVALID_CREDENTIALS` for both wrong credentials and locked accounts (no `ACCOUNT_LOCKED` code).

## Next step
Format `frontend/src/app/RouteGuards.tsx` with Prettier, run `typecheck`, `lint`, `test`, `build`, tick S2 & S3 in `docs/plans/16-12-2026 - upcraft-crm-platform_frontend-shell_plan.md` (with F-3 to F-7, F-9, F-10), then pause for owner "continue" before S4.

## Do not redo
- Do not change `frontend/openapi/openapi.json` or edit `backend/` or `docs/` (except plan checkboxes/results).
- Do not switch `DataTable` to `@tanstack/react-table/legacy` or store tokens/invitation tokens in web storage.

## Context message for the next session
```
Continue work in upcraft-crm-platform on branch feat/development.
Use the context-loader skill, then read docs/handoffs/2026-12-16-1042-frontend-shell-s1-to-s3.md and confirm your understanding in 5 lines or fewer.
Goal: Complete S1-S7 of frontend/ per docs/plans/16-12-2026 - upcraft-crm-platform_frontend-shell_plan.md.
State: S1 ticked and passing; S2 kit/shell and S3 auth/session built with 11 test files (26 tests) passing after the last edit, but RouteGuards.tsx needs Prettier formatting and S2/S3 plan ticks + typecheck/lint/build re-run before S4.
Key decisions: Access token and /join token live in memory only with Web Locks + BroadcastChannel cross-tab refresh; TanStack Table v9 native useTable; openapi-fetch uses window.location.origin baseUrl; eslint@^9 and typescript@^5 pinned.
Do not redo: Do not use @tanstack/react-table/legacy, localStorage/sessionStorage, or edit backend/.
Next step: Format frontend/src/app/RouteGuards.tsx, run typecheck/lint/test/build, update S2/S3 in the plan file, and stop for owner review before S4.
Rules: follow the project AGENTS.md and workspace .agents/rules; git writes need my approval unless this is a scheduled run.
```
