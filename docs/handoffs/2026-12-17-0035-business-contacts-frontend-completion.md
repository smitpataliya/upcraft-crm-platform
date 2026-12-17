# Handoff: Business & Contacts Frontend Completion (FC-1 to FC-13)
Date: 2026-12-17 00:35   Project: upcraft-crm-platform   Branch: claude/zen-rubin-4bdz93   PR: none

## Goal
Close verified Business & Contacts frontend gaps on `claude/zen-rubin-4bdz93` (after `9018d3f`), leaving Inquiry out of scope until owner review/commits complete.

## Done
- Enforced OpenAPI `maxLength` parity in `business-form-schema.ts` & `contact-form-schema.ts` (`city`/`state`/`country` 100, `code` 60, `externalRef` 120) with `src/test/form-limits.test.ts` and dialog boundary test (`FC-1`).
- Added deactivate/activate list & detail + disabled-Add-contact tests (`FC-2`), CRM 403/no-API/no-Contacts-tab access tests (`FC-3`), and `BusinessDetailPage.tsx` cap notice (`FC-4`) + WAI-ARIA tab keyboard nav (`FC-5`).
- Reproduced and fixed stale `businessName` on cached `/contacts` after business rename via `contactsListScope` invalidation in `useBusinesses.ts` (`FC-6`).
- Implemented optional `FC-7` (single `CONTACT_TRAITS` source in `contact-traits.ts`, tolerant string parse in `contacts-api.ts`, raw unknown-trait badges in `ContactFormDialog.tsx`), fixed `businesses.editRowButton` (`FC-8`), and added JSDoc comments (`FC-9`).
- Wrote serial `Business and Contacts` scenario in `frontend/e2e/smoke.spec.ts` (`FC-11`, unrun) and synced `docs/architecture.md`, `docs/modules/business-and-contacts.md`, and plan docs (`FC-12`).

## Not done
- `FC-10` (Step 9 `C-D1` workspace wording rename): skipped awaiting owner wording confirmation (`"Choose a workspace"` / `"Select which workspace you want to open."`).
- Owner-held checks: Docker `mvn test`, live Playwright `npm run smoke`, browser/screen-reader pass, `ADR-0014` acceptance, and approving commits.
- Next module: Inquiry (master lists + outbox), after Business & Contacts commits land.

## Decisions (and why)
- Kept `BusinessPicker.tsx` debounced server search (50/page); retired 100-cap and `firstActiveBusinessId` (already removed in `9018d3f`).
- Extracted `createBusinessFormSchema` / `createContactFormSchema` into `*-form-schema.ts` so `react-refresh/only-export-components` lint stays at 0 warnings.
- Corrected old `2026-12-16-2345` handoff claims: `9018d3f` is committed/pushed, 59 CRLF files (not 66), baseline had 186 tests (now 197), and stale-edit-dialog bug was already fixed in `9018d3f`.

## Files changed
- `frontend/src/features/businesses/{business-form-schema.ts,BusinessFormDialog.tsx,BusinessDetailPage.tsx,BusinessesPage.tsx,useBusinesses.ts,__tests__/businesses-page.test.tsx}`
- `frontend/src/features/contacts/{contact-form-schema.ts,contact-traits.ts,contacts-api.ts,ContactFormDialog.tsx,__tests__/contacts-page.test.tsx}`
- `frontend/src/features/access/__tests__/access.test.tsx`, `frontend/src/lib/query-keys.ts`, `frontend/src/locales/en.json`, `frontend/src/test/form-limits.test.ts`, `frontend/e2e/smoke.spec.ts`
- `docs/{architecture.md,modules/business-and-contacts.md,plans/16-12-2026 - upcraft-crm-platform_business-and-contacts_plan.md,plans/16-12-2026 - upcraft-crm-platform_business-and-contacts-frontend-completion_plan.md}`

## Verification
- `typecheck`, `lint` (`--max-warnings=0`), `api:check`, `build` (2.76s) -> passed.
- `prettier --check` on 15 changed `src/` files -> passed; `e2e/smoke.spec.ts` -> passed with `--end-of-line auto` (CRLF preserved).
- Vitest `--maxWorkers=2` and default parallelism (`npm test`) -> both passed: 33 files, 197 tests.
- `mvn test` (Docker), `npm run smoke`, browser check -> not run (owner-held).

## Open problems
- Repo-wide `format:check` warns on 59 untouched CRLF files; keep formatting scoped to changed files.
- `FC-7` (tolerant trait parsing) is optional and awaits owner acceptance.

## Next step
Confirm `C-D1` workspace wording (if desired), approve the grouped commits on `claude/zen-rubin-4bdz93`, run Docker `mvn test` and `npm run smoke`, then plan Inquiry.

## Do not redo
- Do not switch Vitest to `pool: 'vmThreads'`, change timeouts (`15_000` / `25_000`), revert to 100-business picker cap, run repo-wide Prettier, or edit `.env`, `backend/`, `openapi.json`, or `2026-12-16-2345-business-contacts-frontend.md`.

## Context message for the next session
```
Continue work in upcraft-crm-platform on branch claude/zen-rubin-4bdz93.
Use the context-loader skill, then read docs/handoffs/2026-12-17-0035-business-contacts-frontend-completion.md and confirm your understanding in 5 lines or fewer.
Goal: Approve Business & Contacts completion commits (and optional C-D1 workspace rename), run Docker mvn test + smoke, then plan Inquiry (master lists + outbox).
State: Business & Contacts frontend completion (FC-1..FC-9, FC-11 written, FC-12, FC-13) is implemented and uncommitted; typecheck, lint, api:check, build, changed-file prettier, and 33 Vitest files (197 tests) pass. FC-10 (C-D1 rename), Docker mvn test, and live smoke remain.
Key decisions: Keep BusinessPicker search (50/page); extracted *-form-schema.ts for react-refresh; FC-7 tolerant trait parsing implemented as optional.
Do not redo: Do not enable vmThreads, change Vitest timeouts, run repo-wide Prettier, or modify .env, backend/, openapi.json, or 2026-12-16-2345-business-contacts-frontend.md.
Next step: Review/approve the grouped commits and C-D1 wording, run Docker mvn test and npm run smoke, then design the Inquiry module plan.
Rules: follow the project AGENTS.md and workspace .agents/rules; git writes need my approval unless this is a scheduled run.
```
