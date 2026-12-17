# upcraft-crm-platform - Business and Contacts frontend completion Plan

## Task Level: T1 (bounded)
Why: no new endpoint, table or dependency. Every item follows a pattern that already exists in `frontend/src/features/businesses` and `features/contacts`. The one cross-cutting item (the C-D1 wording) only changes strings and the tests that read them.
## Status: IMPLEMENTED (except Step 9 C-D1 rename, skipped pending owner wording confirmation, and Step 13 commit, awaiting owner approval)

Parent plan: `docs/plans/16-12-2026 - upcraft-crm-platform_business-and-contacts_plan.md` (section 5.4, BC-16 to BC-20).
Handoff checked: `docs/handoffs/2026-12-16-2345-business-contacts-frontend.md`.
Scope: Business and Contacts frontend only. The Inquiry module (master lists, outbox) is out of scope.

## 1. Confirmed Understanding

### 1.1 Verified baseline (run on 16-12-2026 against commit `9018d3f`, which is already pushed)
| Handoff claim | Verdict | Evidence |
|---|---|---|
| `typecheck` passes | Confirmed | `npm run typecheck` |
| `lint` passes (`--max-warnings=0`) | Confirmed | `npm run lint` |
| `api:check` passes | Confirmed | `npm run api:check` |
| `build` passes | Confirmed | `npm run build` (1.2 s; 731 kB main-chunk size warning, pre-existing style warning only) |
| Prettier clean on changed files | Confirmed | `prettier --check` on all 25 committed frontend files |
| 32 Vitest files, 169 tests pass | Partly | 32 files pass; **186 tests**, because 17 tests were added after the handoff |
| Default pool, `asyncUtilTimeout` 15 s, no `vmThreads` | Confirmed | `src/test/setup.ts`, `vitest.config.ts` (`testTimeout` 25 s) |
| Docker `mvn test`, `npm run smoke`, ADR-0014 accepted, C-D1 rename | Pending | not run by this review |

Handoff errors to correct in the docs (step 11): 12 tests (is 29), 66 CRLF files (is 59), the stale-edit-dialog "open problem" (fixed in `9018d3f`), the picker cap of 100 and `firstActiveBusinessId` (both gone), and "commit pending" (committed and pushed).

### 1.2 Goal
Close the verified gaps so that the module meets section 5.4 and BC-16 to BC-20 on the frontend side, without redoing anything listed in section 2.

### 1.3 In scope
- The four real gaps (FC-1 to FC-4 below) and the low findings (FC-5 to FC-9).
- The C-D1 wording rename in the shell (FC-10), after the owner confirms the wording.
- A Business and Contacts scenario in the owner-run smoke spec (FC-11).
- Docs that are out of date because of this module (FC-12).

### 1.4 Out of scope (non-goals)
- Inquiry, Lead, Deal and every other CRM module.
- Backend, database, `.env` files, `openapi.json` (no contract change is planned).
- A contact detail page or `/contacts/:id` route (not in the parent plan; `getContact` stays unused by the UI on purpose).
- Repo-wide formatting, and any change to the 59 old CRLF files.
- Owner-held checks: Docker `mvn test`, ADR-0014 acceptance, the manual screen-reader pass, and running the smoke test.

## 2. Assumptions and Constraints
| Item | Class | Detail |
|---|---|---|
| Keep the default Vitest pool, `asyncUtilTimeout` 15 s, `testTimeout` 25 s | CONFIRMED (owner brief, handoff) | Never `pool: 'vmThreads'` (breaks MSW `WritableStream`). |
| Never run repo-wide `format:check` or `--write`; leave CRLF files alone | CONFIRMED | Prettier only on files changed in this task, by explicit path. |
| Do not modify `.env`, `backend/` | CONFIRMED | |
| Business picker on `/contacts` | **DECIDED by the owner (16-12-2026): keep the search picker** | The owner brief said "keep the picker capped at 100 businesses". Commit `9018d3f` had replaced it, at the owner's earlier request to fix the medium findings, with a debounced server-side search (50 per page) in `BusinessPicker.tsx`. The owner confirmed the search picker stays; the 100 cap is retired. |
| `ContactFormDialog` reset key on primitive `firstActiveBusinessId` | CONFLICT, obsolete | `firstActiveBusinessId` no longer exists. The effect keys on `[open, existingContact, lockedBusinessId, form]`. The reason for the old rule (no inline-array reset loop) no longer applies, because no array is a dependency. |
| Another writer edits these files at the same time | CONFIRMED (seen twice earlier in this work) | Run `git status` and `git diff` on each file before editing it; stage by name; never stage files this plan did not touch. |
| Git writes (add, commit, push) | CONFIRMED | Only after the owner approves the exact commands in chat. `gh` is not installed on this machine, so a pull request is opened in the browser. |
| `task-brief`, `contract-lens`, `verify-lens` MCP servers are unavailable | CONFIRMED | Manual contract comparison (section 10) and the project's own gate commands replace them. |
| Release-1 sizes: at most 5,000 businesses and 20,000 contacts per workspace; `/businesses/{id}/contacts` returns at most 200 | CONFIRMED (backend plan, OpenAPI) | Drives FC-4. |

## 3. Pre-Mortem and Material Risks
- Weakest link: the new tests are slow jsdom tests that load lazy route chunks. A flaky timeout would hide a real regression. Mitigation: no timeout changes; verify with `--maxWorkers=2`, then once with default parallelism; fail the step on any red test.
- Likeliest failure modes:
  1. FC-6 invalidates too much and causes refetch storms on every business edit. Mitigation: invalidate only the tenant's contact list scopes, not details or businesses.
  2. FC-10 rename also changes the CRM-business strings ("Choose a business" in the contact form is correct and must stay). Mitigation: a grep list of every string to change and every string to keep, reviewed before editing.
  3. FC-7 makes the response schema tolerant and hides a real contract change. Mitigation: `api:check` still compares the generated types; only the runtime parse is relaxed, and unknown traits are shown as their raw text.
- A concurrent writer overwrites a step. Mitigation: re-read each file immediately before editing (section 2).

## 4. ADR Reference
N/A. ADR-0014 was "Proposed" when this plan was written; the owner accepted it on 17-12-2026 (carry-over step BP-10), so it is not part of this plan.

## 5. Acceptance Criteria
| ID | Criterion (Given / When / Then) | Basis | Verified by | Result |
|---|---|---|---|---|
| FC-1 | Given the OpenAPI `maxLength` of every Business and Contact request field, when a form value is one character over, then the form shows an inline error and sends nothing; at exactly the limit it is accepted | CONFIRMED gap (city, state, country 120 vs 100; code 80 vs 60; externalRef 80 vs 120) | new `form-limits.test.ts` reading `openapi/openapi.json`, plus one dialog test | Pass (`form-limits.test.ts`, `businesses-page.test.tsx`) |
| FC-2 | Given a member with BUSINESSES write, when deactivating from the list and from the detail page, then a confirm dialog opens, the row or page shows Inactive, the Activate action appears, and a toast is announced; when activating, the reverse; and "Add contact" is disabled while the business is inactive | CONFIRMED gap (no happy-path test) | `businesses-page.test.tsx` | Pass (`businesses-page.test.tsx`) |
| FC-3 | Given a role without BUSINESSES or CONTACTS read, when opening `/businesses`, `/businesses/<id>` or `/contacts`, then the 403 page shows with no request to those APIs and no menu entry; given BUSINESSES read but no CONTACTS read, the detail page has no Contacts tab and makes no contacts request | CONFIRMED gap (guards exist, untested) | `access.test.tsx` additions | Pass (`access.test.tsx`) |
| FC-4 | Given a business with more contacts than the 200 the API returns, when the Contacts tab is open, then a notice says how many are shown out of the total, and the tab count still shows the total | CONFIRMED gap | `businesses-page.test.tsx` | Pass (`businesses-page.test.tsx`) |
| FC-5 | Given the Overview and Contacts tabs, when using the keyboard, then Left/Right/Home/End move between tabs, only the active tab is in the tab order, and each tab and panel are linked by `aria-controls` and `aria-labelledby` | Review finding (not re-tested this session) | `businesses-page.test.tsx`, axe | Pass (`businesses-page.test.tsx`) |
| FC-6 | Given a contact list loaded before a business is renamed, when the rename is saved, then the contacts list and the business Contacts tab show the new name without a reload | Review finding. **Reproduce first**: write the failing test, then fix. If it does not fail, drop FC-6. | `businesses-page.test.tsx` | Pass (`businesses-page.test.tsx`, reproduced first then fixed) |
| FC-7 | Given the trait list, then it is defined once in `contact-traits.ts`; a contact with a trait the frontend does not know still renders (raw text) instead of breaking the page | Review finding; **optional** (owner may reject; see section 7) | `contacts-page.test.tsx` | Pass (`contacts-page.test.tsx`) |
| FC-8 | Given the Businesses list, then the visible Edit label uses a Businesses key, not `contacts.editButton` | Review finding | existing tests keep passing | Pass (`BusinessesPage.tsx` uses `businesses.editRowButton`) |
| FC-9 | Given `normalizeTimeForInput`, `createContactFormSchema`, `createBusinessFormSchema`, then each has a purpose comment | Workspace rule (react-nextjs) | review | Pass (`ContactFormDialog.tsx`, `contact-form-schema.ts`, `business-form-schema.ts`) |
| FC-10 | Given the owner-approved wording, then the shell says "workspace" for the buyer's company (sign-in chooser title and subtitle, `TENANT_NOT_SELECTED` message) and every CRM-business string is unchanged | Owner decision C-D1 | `select-business.test.tsx`, `join.test.tsx`, `e2e/smoke.spec.ts` heading, grep review | Skipped (not approved yet by owner) |
| FC-11 | Given a real backend, when the smoke spec runs, then it creates a business, adds, edits and deletes a contact, deactivates and activates the business, and deletes it; no token is in browser storage | New | `e2e/smoke.spec.ts` (written here, **run by the owner**) | Not done (written in `e2e/smoke.spec.ts`; unrun — owner runs against real backend) |
| FC-12 | Given the docs, then `architecture.md`, the module doc and the parent plan agree with the code (built, 186+ tests, search picker, known limits) | CONFIRMED gap (`architecture.md` still says "Planned (not yet built)") | review | Pass (docs + new handoff updated) |
| FC-13 | Given the finished work, then `typecheck`, `lint`, `api:check`, `build`, Prettier on the changed files and the full Vitest suite pass | Parent BC-20 | the six gates | Pass (`33` files, `197` tests) |

## 6. Non-Functional Requirements
- No new network request on page load. FC-4 uses the summary count that the detail page already loads.
- No new dependency. Bundle size should not grow beyond the few lines of FC-5 and FC-4.
- Accessibility: the tabs follow the WAI-ARIA tabs pattern (FC-5). All new text goes through `en.json`.

## 7. Options Considered
| Decision | Option | Choice |
|---|---|---|
| Contacts business picker | A: keep search picker (current, loads 50 per search). B: revert to a 100-row list | **A (owner confirmed 16-12-2026)**, because B cannot show business 101 and the review finding was a medium. |
| FC-4 cap notice | A: notice only. B: page through `/contacts?businessId=` inside the tab | **A**. B adds a second list and the 200 cap is a rare case in release 1. |
| FC-7 trait parsing | A: keep the strict enum. B: tolerant runtime parse and a single constant | **B** is recommended, but A is acceptable. This is the item most likely to be rejected. |

## 8. Architecture and Data Flow
No change. All fixes sit inside the existing feature folders and use the existing TanStack Query keys, which are tenant-scoped.

## 9. Affected Code
| # | File | Change | Item |
|---|---|---|---|
| 1 | `frontend/src/features/businesses/BusinessFormDialog.tsx` | Modify: six limits; JSDoc | FC-1, FC-9 |
| 2 | `frontend/src/features/contacts/ContactFormDialog.tsx` | Modify: JSDoc; single trait list | FC-7, FC-9 |
| 3 | `frontend/src/features/contacts/contact-traits.ts`, `contacts-api.ts` | Modify: one trait list; tolerant parse | FC-7 |
| 4 | `frontend/src/features/businesses/BusinessDetailPage.tsx` | Modify: cap notice; tab ARIA and keys | FC-4, FC-5 |
| 5 | `frontend/src/features/businesses/BusinessesPage.tsx` | Modify: Edit label key | FC-8 |
| 6 | `frontend/src/features/businesses/useBusinesses.ts` | Modify only if FC-6 reproduces: invalidate contact list scopes after a business update | FC-6 |
| 7 | `frontend/src/locales/en.json` | Modify: notice text, Edit key, C-D1 wording | FC-4, FC-8, FC-10 |
| 8 | `frontend/src/test/form-limits.test.ts` (new) | Boundary tests from `openapi.json` | FC-1 |
| 9 | `frontend/src/features/businesses/__tests__/businesses-page.test.tsx`, `contacts/__tests__/contacts-page.test.tsx` | Add tests | FC-2, 4, 5, 6, 7 |
| 10 | `frontend/src/features/access/__tests__/` (extend or new `crm-access.test.tsx`) | Add tests | FC-3 |
| 11 | `frontend/src/features/auth/__tests__/select-business.test.tsx`, `join.test.tsx`, `frontend/e2e/smoke.spec.ts` | Heading text | FC-10 |
| 12 | `frontend/e2e/smoke.spec.ts` | New serial describe for Business and Contacts | FC-11 |
| 13 | `docs/architecture.md`, `docs/modules/business-and-contacts.md`, the parent plan | Update | FC-12 |

The CRM-business strings that must not change under FC-10 include (non-exhaustive; the grep list in step 9 settles the rest) `contacts.form.chooseBusiness`, `contacts.validation.businessRequired` ("Choose a business.") and the `contacts-page.test.tsx` assertion on it.

## 10. Contract Comparison (manual; `contract-lens` unavailable)
Source: `frontend/openapi/openapi.json` (`maxLength` per field).
| Field | Backend | Form today | Action |
|---|---|---|---|
| business `city`, `state`, `country` | 100 | 120 | change to 100 |
| business `code` | 60 | 80 | change to 60 |
| business `externalRef` | 120 | 80 | change to 120 |
| business `name` 200, `website` 500, `email` 254, phones 40, `addressLine` 300, `industry` 120, `services` 500 | as listed | same | none |
| contact `fullName` 200, `title` 120, `email` 254, `phone` 40, `linkedinUrl` 500, `responsibility` 500, `remarks` 2000, 8 traits | as listed | same | none (locked in by FC-1 test) |

No endpoint, request shape or error code changes. `api:check` must still pass unchanged.

## 11. Regression Matrix
| Changed item | Dependent | Potential failure | Risk | Test that guards it |
|---|---|---|---|---|
| Business limits | Create/edit business | Valid long values rejected, or short ones accepted | Low | FC-1 |
| Tab markup | axe checks, tab-switch tests | Role or label query breaks | Medium | existing axe tests plus FC-5 |
| Trait parse | Contacts list, business Contacts tab | Page fails on an unknown value | Low | FC-7 |
| Business update invalidation | Contacts queries, tenant switch | Extra refetches; cross-tenant cache leak | Medium | FC-6 and the two BC-18 tests |
| C-D1 wording | Auth tests, smoke heading | Missed string, red tests | Low | FC-10 grep list |
| en.json | Everything | Missing key shows the key text | Low | typecheck of keys is not available, so the tests render the new text |

## 12. Rollout and Rollback
Frontend only, no migration. Each step is its own small change. Rollback is a revert of that commit. The backend and the OpenAPI snapshot are not touched, so there is no ordering constraint.

## 13. Implementation Checklist
Order is chosen so that tests land before fixes and the owner decision comes before the shell rename.
- [x] 0. Baseline: `git status`; full Vitest run (`--maxWorkers=2`) recorded (186 tests expected)
- [x] 1. FC-1: limits test first (fails), then the limit changes (5 mismatched fields in `BusinessFormDialog` / `business-form-schema.ts`)
- [x] 2. FC-2: activate and deactivate tests (pass)
- [x] 3. FC-3: access and menu tests (pass)
- [x] 4. FC-6: write the failing rename test; fixed via `contactsListScope` invalidation on business update
- [x] 5. FC-4: cap notice, with test
- [x] 6. FC-5: tab keyboard and ARIA, with test
- [x] 7. FC-7: optional tolerant trait parsing and single `CONTACT_TRAITS` source of truth
- [x] 8. FC-8 and FC-9: label key and comments
- [ ] 9. FC-10: skipped — awaiting owner confirmation of wording ("Choose a workspace" and "Select which workspace you want to open.")
- [x] 10. FC-11: write the smoke scenario (the owner runs it against a real backend)
- [x] 11. FC-12: docs, and a new handoff that corrects the old one
- [x] 12. FC-13: six gates, Prettier on changed files only, full suite twice; `upcraft-code-review` on the diff
- [ ] 13. Commit: grouped as (tests and fixes), (C-D1 rename, once approved), (docs), each only after the owner approves the exact commands

## 14. Owner-held items (not done by this plan)
Docker `mvn test`; `npm run smoke` with a real backend (needs FC-11 first, since the current smoke spec has no Business or Contacts steps); ADR-0014 acceptance; manual screen-reader pass; pushing and opening the pull request (browser, since `gh` is missing).

## 15. Not verified by the review behind this plan
Findings FC-5 to FC-9 come from the earlier code review and were not re-tested. FC-6 may turn out not to be a bug. Nothing was checked in a browser. The backend suite was not re-run.
