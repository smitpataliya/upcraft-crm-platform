# Handoff: My follow-ups queue frontend and login diagnosis
Date: 2026-12-17   Project: upcraft-crm-platform   Branch: claude/zen-rubin-4bdz93   PR: none

## Goal
Complete, verify, and prepare commit/handoff of the read-only `/follow-ups` queue screen (`Q-1`–`Q-9`) in `frontend/`, leaving uncommitted Master Data and Follow-ups work clean for owner review.

## Done
- Regenerated API types (`npm run api:gen`) with `GET /api/v1/follow-ups` and wrote `docs/plans/17-12-2026 - upcraft-crm-platform_follow-up-queue_plan.md`.
- Built `frontend/src/features/follow-ups/`: `follow-up-constants.ts`, `parent-type-routes.ts`, `follow-ups-api.ts`, `useFollowUps.ts`, `FollowUpItemParts.tsx`, `FollowUpsPage.tsx`, `__tests__/follow-ups-page.test.tsx`.
- Added signed-in-only `"My work"` -> `"My follow-ups"` nav group (`frontend/src/lib/permissions.ts`, `frontend/src/app/AppShell.tsx`), `/follow-ups` route without `RequireAccess` (`RouteGuards.tsx`, `router.tsx`), i18n keys (`src/locales/en.json`), MSW handlers/fixtures (`src/mocks/`), and `/follow-ups` check in `src/test/a11y.test.tsx`.
- Answered owner's `/login` screenshot (`INVALID_CREDENTIALS` trace `cf95a895-0c21-4f63-b030-2d7b9e8e0785`): no default user seeded in migrations; documented `--spring.profiles.active=provision` + `/accept-invitation` steps and 15m lockout rules.

## Not done
- `follow-ups-page.test.tsx` `Q-6b` detaches the rendered `<span>` element right as `FollowUpsPage` re-renders with un-memoized `columns`; temporary debug check in `Q-6b` (`line 274-278`) still needs cleanup.
- Re-run `typecheck`, `lint`, `api:check`, `prettier --check`, `build`, and full `vitest` after final edits; tick `Q-1`–`Q-9` in `docs/plans/17-12-2026 - upcraft-crm-platform_follow-up-queue_plan.md`.
- Owner checks still pending: real backend, browser verification, Playwright smoke test, `git add`/`commit`.

## Decisions (and why)
- `SIGNED_IN_NAVIGATION_GROUPS` (`MY_WORK` -> `/follow-ups`, `CalendarCheck`) added in `permissions.ts` + rendered above page groups in `AppShell.tsx`, guarded only by `ProtectedShellLayout` (not `RequireAccess`): keeps `BuiltPageCode` strict and ensures zero-page-rights members see `/follow-ups`. Rejected adding a fake `PageCode`.
- Compact viewport toggle via `matchMedia('(max-width: 767px)')` renders `<DataTable>` on desktop and `<ul>` cards on mobile without duplicate DOM text in jsdom.

## Files changed
- docs/plans/17-12-2026 - upcraft-crm-platform_follow-up-queue_plan.md - implementation plan (`Q-1`–`Q-9` unticked)
- frontend/src/features/follow-ups/* - API client, constants, empty `PARENT_TYPE_ROUTES`, hooks, parts, page, MSW tests
- frontend/src/lib/{permissions.ts,query-keys.ts}, src/app/{AppShell.tsx,RouteGuards.tsx,router.tsx}, src/locales/en.json, src/mocks/{fixtures.ts,handlers.ts}, src/test/a11y.test.tsx - `/follow-ups` wiring, mocks, a11y
- Pre-existing uncommitted in git: `.agents/rules/project-overrides.md`, `.gitignore`, `docs/domain-glossary.md`, `docs/handoffs/2026-12-16-1042-frontend-shell-s1-to-s3.md`, `frontend/openapi/openapi.json`, `schema.generated.ts`, `src/features/master/*`, `scripts/`

## Verification
- `npm --prefix upcraft-crm-platform/frontend exec -- prettier --write ...` & `--check --end-of-line auto` (16 files) -> passed before final `Q-6b` debug edit.
- `npm --prefix upcraft-crm-platform/frontend run api:check`, `typecheck`, `lint` -> all passed earlier, now stale after final test edits.
- Full Vitest (`--maxWorkers=2`, before `Q-6` split): 34/35 files, 215/216 tests passed (only `Q-6` failed).
- `follow-ups-page.test.tsx` (`-t Q-6b` debug run): `Q-6a` passed, `Q-6b` failed at line 275 (`Detached after findByText`).

## Open problems
- `Q-6b` failure (`Detached after findByText` while `document.body` already shows `Confirm enterprise pricing quote`, `Priya Nair`, `Unknown member`): un-memoized `columns` in `FollowUpsPage.tsx` causes `@tanstack/react-table` cell node replacement when `assigneeMembersQuery` resolves. Wrap `columns` in `useMemo` and remove debug error throw in `Q-6b`.
- `query-lens` MCP errored (`Failed to initialize MySQL pool: Invalid URL`) when checking Postgres.

## Next step
In `frontend/src/features/follow-ups/FollowUpsPage.tsx`, wrap `columns` in `useMemo`, remove the temporary `!foundSubjectElement.isConnected` throw in `frontend/src/features/follow-ups/__tests__/follow-ups-page.test.tsx`, format changed files with Prettier, tick `Q-1`–`Q-9` in `docs/plans/17-12-2026 - upcraft-crm-platform_follow-up-queue_plan.md`, and run `api:check`, `typecheck`, `lint`, and full `vitest`.

## Do not redo
- Do not add a synthetic `PageCode` to `BUILT_FEATURE_REGISTRY` or wrap `/follow-ups` in `<RequireAccess>`.
- Do not run repo-wide Prettier (`format:check` fails on untouched CRLF files) or edit `src/features/master/`, `src/features/contacts/`, `backend/`, or `.env`.

## Context message for the next session
```
Continue work in upcraft-crm-platform on branch claude/zen-rubin-4bdz93.
Use the context-loader skill, then read docs/handoffs/2026-12-17-1037-follow-up-queue-frontend.md and confirm your understanding in 5 lines or fewer.
Goal: Finish and verify the read-only My follow-ups queue (/follow-ups) without disturbing uncommitted Master Data changes.
State: Follow-ups feature, routes, nav, mocks, and a11y/queue tests are written; 34/35 test files passed, only Q-6b fails due to un-memoized columns detaching cell nodes on re-render plus a temporary diagnostic check in Q-6b.
Key decisions: Keep SIGNED_IN_NAVIGATION_GROUPS outside BuiltPageCode and guard /follow-ups by sign-in only; use matchMedia('(max-width: 767px)') for mobile cards.
Do not redo: Do not add a fake PageCode or RequireAccess on /follow-ups, run repo-wide Prettier, or edit master/contacts/backend files.
Next step: Wrap columns in useMemo in FollowUpsPage.tsx, restore clean Q-6b assertion, Prettier-check changed files, tick Q-1..Q-9 in the plan, and run api:check, typecheck, lint, and full vitest.
Rules: follow the project AGENTS.md and workspace .agents/rules; git writes need my approval unless this is a scheduled run.
```
