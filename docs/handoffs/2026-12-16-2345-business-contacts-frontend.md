# Handoff: Business & Contacts Frontend (BC-16 to BC-20)
Date: 2026-12-16 23:45   Project: upcraft-crm-platform   Branch: claude/zen-rubin-4bdz93   PR: none

## Goal
Complete and verify the Business and Contacts frontend (`frontend/`) on branch `claude/zen-rubin-4bdz93` per `docs/plans/16-12-2026 - upcraft-crm-platform_business-and-contacts_plan.md`, ready for owner review and commit.

## Done
- Implemented Businesses screens & hooks (`frontend/src/features/businesses/*`, `/businesses`, `/businesses/$businessId` Overview + Contacts tabs).
- Implemented Contacts screens & hooks (`frontend/src/features/contacts/*`, `/contacts`, `ContactFormDialog` with locked business on edit per `C-D5`, working-hours pair/order, 8 traits).
- Enforced safe external links (`frontend/src/lib/safe-url.ts`), tenant-scoped query keys (`frontend/src/lib/query-keys.ts`), access registry/routes (`frontend/src/lib/permissions.ts`, `RouteGuards.tsx`, `router.tsx`), and fixed `ContactFormDialog` `activeBusinesses` render loop + `DataTable` mount search-debounce no-op.
- Added MSW CRM handlers/fixtures (`frontend/src/mocks/*`), `ResizeObserver` test stub + 15s `asyncUtilTimeout` (`frontend/src/test/setup.ts`), Windows path fix (`security.test.ts`), and 12 Vitest tests (`businesses-page.test.tsx`, `contacts-page.test.tsx`).
- Updated `docs/modules/business-and-contacts.md`, `docs/plans/16-12-2026 - upcraft-crm-platform_business-and-contacts_plan.md`, and `AGENTS.md`.

## Not done
- Owner `mvn test` with Docker, Playwright `npm run smoke` / browser pass, `ADR-0014` Accepted status, and `C-D1` "Choose workspace" rename.
- Staging and committing current working-tree changes (requires owner approval).
- Next module: Inquiry (needs master-lists engine + transactional outbox).

## Decisions (and why)
- `ContactFormDialog` memoizes `activeBusinesses` and keys `useEffect` on primitive `firstActiveBusinessId`: avoids infinite `form.reset` loop caused by inline `.filter()` arrays.
- Kept default Vitest pool with `asyncUtilTimeout: 15_000` (`setup.ts`) and `testTimeout: 25_000` (`vitest.config.ts`): `vmThreads` lacked `WritableStream` needed by MSW; higher timeouts eliminate cold lazy-chunk JSDOM flakes.
- Business picker on `/contacts` uses `BUSINESS_PICKER_LIMIT = 100` matching backend page cap.

## Files changed
- `frontend/src/features/businesses/*`, `frontend/src/features/contacts/*`, `frontend/src/lib/safe-url.ts` - Businesses & Contacts UI, hooks, Zod API clients, safe URL guard, tests.
- `frontend/src/app/{RouteGuards.tsx,router.tsx}`, `frontend/src/lib/{permissions.ts,query-keys.ts}`, `frontend/src/components/kit/DataTable.tsx`, `frontend/src/locales/en.json` - wiring, i18n, `totalCount`, mount search guard.
- `frontend/src/mocks/{fixtures.ts,handlers.ts}`, `frontend/src/test/{setup.ts,security.test.ts}`, `frontend/vitest.config.ts` - MSW handlers, test timeout/ResizeObserver, Windows fix.
- `AGENTS.md`, `docs/modules/business-and-contacts.md`, `docs/plans/16-12-2026 - upcraft-crm-platform_business-and-contacts_plan.md` - status & results updated.

## Verification
- `prettier --check` on all 24 modified/new frontend files -> passed.
- `npm --prefix upcraft-crm-platform/frontend run typecheck` -> passed.
- `npm --prefix upcraft-crm-platform/frontend run lint` -> passed (`--max-warnings=0`).
- `npm --prefix upcraft-crm-platform/frontend run api:check` -> passed (`openapi/openapi.json`).
- `npm --prefix upcraft-crm-platform/frontend test` -> 32/32 files, 169/169 tests passed.
- `npm --prefix upcraft-crm-platform/frontend run build` -> passed (`2.16s`).
- `mvn test` (Docker) and `npm run smoke` -> not run in this frontend wrap-up.

## Open problems
- Repo-wide `npm run format:check` warns on 66 untouched CRLF-checked-out files on Windows; leave untouched files unformatted per `AGENTS.md`.
- `BusinessesPage` and `ContactsPage` pass clicked row snapshot into `FormDialog` (unlike `BusinessDetailPage`'s live-ID lookup), so retrying inside an already-open edit dialog after `409 *_VERSION_CONFLICT` uses the initial `version` until reopened.

## Next step
Approve and run the Business & Contacts commit on `claude/zen-rubin-4bdz93`, run `mvn test` (Docker) and live smoke check, then plan the Inquiry module.

## Do not redo
- Do not switch Vitest to `pool: 'vmThreads'` (breaks MSW `WritableStream`), do not run repo-wide Prettier, and do not touch `.env` or `backend/`.

## Context message for the next session
```
Continue work in upcraft-crm-platform on branch claude/zen-rubin-4bdz93.
Use the context-loader skill, then read docs/handoffs/2026-12-16-2345-business-contacts-frontend.md and confirm your understanding in 5 lines or fewer.
Goal: Complete owner verification/commit of Business & Contacts, then plan and build the Inquiry module (master lists + outbox).
State: Business & Contacts backend and frontend are built; frontend typecheck, lint, api:check, build, changed-file prettier, and 32 Vitest files (169 tests) pass. Docker mvn test, smoke test, and git commit are pending.
Key decisions: Keep default Vitest pool with 15s asyncUtilTimeout; ContactFormDialog keys reset on primitive firstActiveBusinessId; Contacts picker capped at 100 in release 1.
Do not redo: Do not enable vmThreads in vitest.config.ts, run repo-wide format:check --write, or modify .env.
Next step: Run Docker mvn test and smoke check or approve Business & Contacts commit, then design the Inquiry module plan.
Rules: follow the project AGENTS.md and workspace .agents/rules; git writes need my approval unless this is a scheduled run.
```
