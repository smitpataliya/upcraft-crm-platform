# upcraft-crm-platform - What is pending, and what goes to the Antigravity Gemini model

## Task Level: T1 (a split of known work; each package is bounded and has its own acceptance criteria)
## Status: Proposed, 17-12-2026. Waiting for the owner to paste GP-7 now and GP-6 after the owner steps in section 4. Nothing has been given to the model yet.

Continues `17-12-2026 - upcraft-crm-platform_gemini-backend-work_plan.md` (packages GP-1 to GP-7). GP-1 to GP-4 are done and reviewed (GP-1, GP-2 committed; GP-3 and GP-4 reviewed, GP-3 corrected by Claude, both still uncommitted).

## 1. State of the work on 17-12-2026

| Item | State | Owner of the work |
|---|---|---|
| GP-1, GP-2 | Done, committed (`b0cf209`, `d5d5ec3`); only the ticked checkboxes of their plan file are uncommitted | done |
| GP-3 `docs/11-bulk-mail.md`, GP-4 `.github/dependabot.yml` | Reviewed by Claude. GP-4 accepted. GP-3 had unsupported Gmail and Postmark figures, a DPDP link that could not be opened (HTTP 403), three wrong section references and two internal contradictions; Claude corrected them. Uncommitted | owner commits; owner opens the MeitY link once |
| GP-5 (`InquiryEngagementController` and tests IQ-10, IQ-11) | **Done by Claude inside M3.** Do not give it to Gemini | done, uncommitted |
| M3 Inquiry backend (`V12__inquiry.sql`, module `inquiry`, 2 controllers, tests) | Written. The 13 inquiry test classes pass (56 tests). **Full `mvn test` on Docker, 17-12-2026: 368 tests, 0 failures, 0 errors, 0 skipped** (includes `ModularityTest`, `RlsCatalogGuardTest`, `EndpointAccessGuardTest`, `OpenApiDocumentTest`); the generated OpenAPI file contains the inquiry paths | Claude |
| M3.3 list and search measurement at about 100k rows | Not done | Claude |
| M3.4 code review and security review of M3, fixes, OpenAPI snapshot, docs | Not done. The snapshot copy needs the owner's yes | Claude (docs go to GP-7, see below) |
| M3.5 commits | Waiting for the owner to approve the exact git commands, one commit per step | owner |
| **GP-7** docs for M3 | Ready to hand over now | Gemini |
| **GP-6** Inquiry frontend | Ready to hand over once the owner steps in section 4 are done | Gemini |
| M4 outbox, notification email | Not started. T3: cross-tenant worker; stays with Claude | Claude |
| M5 public intake (API keys, CAPTCHA, public endpoint) | Not started. T3: anonymous endpoint; stays with Claude | Claude |
| BP-8 security review of the whole backend | Not started. Must stay independent of the code's author | Claude |
| BP-9 adopt an INVITED account at provisioning | Not started; changes a `SECURITY DEFINER` function | Claude |
| BP-3 ArchUnit rules, BP-12 performance measurement | Owner said "later" | not now |
| Remaining CRM screens (Leads, Deals, Tickets, Templates, Bulk Mail, other master lists, Settings) | Cannot start: no backend exists for them | later |
| Push of three local commits (`b0cf209`, `d5d5ec3`, `3404413`) and the first run of the CI workflows on GitHub | Owner's decision; the workflows are written but have never run on GitHub | owner |

## 2. Packages for Gemini

| Id | What | Why it suits Gemini | Touches | Prompt file |
|---|---|---|---|---|
| **GP-7** | Document M3 as built: doc 04 rows, doc 05 endpoints, new `docs/modules/inquiry.md`, project `AGENTS.md` status, one line in ADR-0017. Every statement must point to the code it came from | Reading code and writing; a wrong sentence is caught by spot-checking against the cited file; no production code | `docs/04-data-model.md`, `docs/05-api-design.md`, `docs/modules/inquiry.md` (new), `AGENTS.md`, `docs/decisions/ADR-0017*`, its own plan file | `17-12-2026 - upcraft-crm-platform_gemini-prompt-inquiry-docs.md` |
| **GP-6** | The Inquiry frontend: list with status tiles and filters, create form, detail page with edit, status, assign, close and the engagement panel (notes, assignments, follow-ups, conversations, timeline); register `INQUIRY` in the follow-up queue's route registry | Gemini built the earlier screens from written prompts; typed API, MSW tests, no backend change | `frontend/` only, and its own plan file | `17-12-2026 - upcraft-crm-platform_gemini-prompt-inquiry-frontend.md` |

Order and independence: GP-7 and GP-6 share no file, so they can run in two chats at the same time. GP-6 needs the OpenAPI snapshot first (section 4). Neither needs the M3 commits to exist, but Claude reviews each result against the working tree, so do not commit M3 and a Gemini result in one commit.

## 3. What stays with Claude and why
| Item | Why not delegated |
|---|---|
| Finishing M3 (review, security review, measurement, snapshot) | Tenant isolation and a new table; the review must not be done by the author of the code |
| M4, M5, BP-9, BP-8 | Highest-risk parts: a worker that crosses tenants, an anonymous endpoint, a `SECURITY DEFINER` function, an independent security review |
| Any Java production code | The M3 slice is still being reviewed; two authors in one module would hide defects |

## 4. Owner steps before the prompts (in this order)
1. **The full `mvn test` is done** (368 tests, 0 failures). The prompts describe the code as it is now. The M3 code and security review is still to do; if it changes behaviour, Claude updates the prompt facts before you paste, so ask Claude whether the review has changed anything before you paste GP-6.
2. **OpenAPI snapshot (needed for GP-6 only): done 17-12-2026.** The generated file was copied over `frontend/openapi/openapi.json` and the types regenerated.
3. Paste GP-7 (any time). Paste GP-6 after step 2.
4. When a result comes back, tell Claude; Claude reviews it before you commit (section 6).

## 5. Known gaps the prompts tell the model about (so it does not "fix" them)
- **Assigning a colleague needs a member list, and `GET /api/v1/members` needs Read on the `USERS` page.** A role with Write on Inquiries but no right on Users cannot pick a person. GP-6 shows the Assign action only to people who can read `USERS`, and says so in the report. A small backend lookup endpoint (id and name of active members) would remove the gap; it is a backend change and is **not** part of GP-6. **Owner decision: add that lookup in M3 or later? Default: later.**
- The status picker uses `GET /api/v1/masters/INQUIRY_STATUS/items?active=true`, which any signed-in member may call.
- No "convert to lead", no reopen, no delete, no attachments (all out of scope for M3).
- Nothing about speed at large volume is claimed anywhere (M3.3 is not done).

## 6. How each result is reviewed (Claude, before you commit)
1. `git status` and `git diff`: only the allowed files changed; anything else is rejected.
2. GP-7: spot-check ten statements per document against the cited file; any statement without a source or any invented number is removed; the test count is only the one Claude supplies.
3. GP-6: run `npm run api:check`, `typecheck`, `lint`, `test` and `build` myself; read the access logic (`INQUIRIES` Read/Write, `USERS` Read for assign), the error mapping (409 version conflict, 409 closed, 400 codes) and the query keys; check that no id, email or name reaches a URL, a key or a log except the opaque ids the prompt allows; check the follow-up queue test that used `INQUIRY` as its "unregistered" type was changed to a fake code.
4. Then the `commit-and-pr` flow: you approve the exact git commands, one commit per package.

## 7. Risks of the delegation
- **The model edits files it was not given** (backend code, the snapshot, generated types). Prevention: the prompts name allowed files; the review rejects the rest.
- **A test is weakened to pass.** Prevention: the prompts forbid it; Claude reads the assertions.
- **Docs describe the plan, not the code.** The M3 plan differs from the code in six places (listed in the GP-7 prompt). Prevention: the facts block and the "cite the file" rule.
- **The frontend decides what the server decides** (status groups, who may do what, closed state). Prevention: the prompt names each rule as server-owned and the tests check the UI follows the server's answer.
- **Docker or the backend is not running:** GP-6 needs neither (mocked tests only); the report must say the real backend was not exercised.

## 8. Not verified
The code and security review of M3, query counts, speed at large volume, and the whole frontend against a real backend and browser.

## 9. Checklist
- [x] Full `mvn test` result read and reported (368 tests, 0 failures, 17-12-2026)
- [x] OpenAPI snapshot copied (owner yes, 17-12-2026), types regenerated; `api:check` passes, `typecheck` clean, 35 files / 217 tests pass. Snapshot and `schema.generated.ts` are uncommitted and must go in one commit
- [ ] GP-7 pasted, result reviewed, committed
- [ ] GP-6 pasted, result reviewed, committed
- [ ] M3 code review, security review, measurement, commits (Claude and owner)
