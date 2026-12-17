# upcraft-crm-platform - Backend work for the Antigravity Gemini model: delegation plan

## Task Level: T1 (a split of known work; each package is bounded and has its own acceptance criteria)
## Status: Proposed, 17-12-2026. Waiting for the owner's choice of packages and order. Nothing has been given to the model yet.

## 1. Why delegate, and what makes a package safe to give away
The Gemini model already built the frontend screens from written prompts. The same method works for backend work when the package is small, has one clear owner for each file, can be proven by tests that fail loudly, and cannot hurt tenant isolation or authentication if it is subtly wrong. Claude reviews every result before it is committed (the review is the safety net, not the model's own report).

A package is **safe to give** when all of these hold:
- It touches files nobody else is changing now (no overlap with the Inquiry module, M3).
- A wrong result is caught by a test or by reading a short diff.
- It does not change `SECURITY DEFINER` functions, Row-Level Security policies, authentication, authorization rules or the public API.
- It needs no owner decision that has not been made.

## 2. Packages

| Id | What | Why it suits Gemini | Touches | Prompt file |
|---|---|---|---|---|
| **GP-1** | Repair six partial indexes written as `WHERE deleted_at IS NULL` (business, contact, master item). Application queries add `status <> 9`, so PostgreSQL cannot use those indexes. One new migration plus a catalog guard test and three EXPLAIN tests | Mechanical, copy-from-`V10` pattern, proved by catalog and EXPLAIN tests | new `V11` migration, one new test class | `..._gemini-prompt-index-repair-and-runner-test.md` |
| **GP-2** | A missing test: `MasterBackfillRunner` (start-up backfill of master data) has none | Test only, no production change | one new test class | same prompt as GP-1 |
| **GP-3** | `docs/11-bulk-mail.md`: the Bulk Mail design (acceptance criterion AC-17, carry-over item BP-11), with Gmail limits taken from current Google documentation | Research and writing; the model has web search; no code | one new document | `..._gemini-prompt-bulk-mail-design-and-dependabot.md` |
| **GP-4** | `.github/dependabot.yml` (carry-over item BP-7, owner answered "Dependabot config only") | Config file with an official schema | one new file | same prompt as GP-3 |

Order: GP-1 then GP-2 (one chat); GP-3 then GP-4 (a second chat). The two chats are independent and can run at the same time because they share no file.

## 3. Packages that stay with Claude, and why
| Item | Why not delegated |
|---|---|
| **M3 Inquiry, M3.1** (migration, service, numbering, lookup, counters) | New tenant table, Row-Level Security, composite foreign keys and the `assign` transaction: a subtle mistake leaks data across businesses. Also waits for the owner's five answers in the M3 plan |
| **BP-9** (adopt an INVITED account when provisioning) | Changes a `SECURITY DEFINER` provisioning function and an account rule; wrong behaviour either blocks real buyers or adopts the wrong account |
| **BP-8** (security review of the whole backend) | A review is only worth something if it is independent of the code's author; Claude also reviews the Gemini output |
| **BP-3** (ArchUnit rules) | Needs a new dependency; the owner said "later" |
| **BP-12** (performance measurement) | Owner said "later" |
| **M4, M5** (outbox worker, public intake) | Highest-risk part of the slice (cross-tenant worker, anonymous endpoint) |

## 4. Packages to hand over later (prompts are written when their input exists)
| Id | What | Waits for |
|---|---|---|
| **GP-5** | M3.2: the thin `InquiryEngagementController` (notes, assignments, follow-ups and their actions, communications, timeline) and the access and isolation tests IQ-10 and IQ-11. It is a mechanical copy of the test-only `TestParentEngagementController` with the `INQUIRIES` page | M3.1 committed (it needs `InquiryParentLookup` and the owner's answers to the M3 plan) |
| **GP-6** | The Inquiry frontend (list with status tiles, detail with the engagement panel, forms) | M3 backend committed and the OpenAPI snapshot refreshed and committed |
| **GP-7** | Doc updates after each step (doc 05, doc 04, module page) | The step being done |

## 5. Interaction with the Inquiry plan (M3)
- Both GP-1 and M3 add a migration. **GP-1 should be committed first and takes `V11`; M3 then takes `V12`.** The M3 plan says `V11` is tentative; at execution it uses the next free number. If M3 starts first, the GP-1 prompt tells the model to use the next free number instead, so either order works, but do not run both at the same time.
- GP-3 and GP-4 touch nothing M3 touches.

## 6. How each result is reviewed (Claude, before you commit)
1. `git status` and `git diff`: only the files the prompt allows changed (anything else is rejected).
2. Run the checks myself, not from the model's report: for GP-1 and GP-2 the full `mvn test` with Docker; for GP-3 and GP-4 a read-through against the sources.
3. GP-1: read the migration line by line against `V7` and `V8` (same columns and sort order, only the predicate changed), check the "deleted_at and status change together" claim in the code, and check the three EXPLAIN tests would fail with the old indexes (by reading what they assert).
4. GP-3: spot-check ten statements about the current system against the cited files, and open every cited URL for the Gmail and provider figures. A figure without a source is removed.
5. GP-4: parse the YAML and compare against the official options reference.
6. Then the usual `commit-and-pr` flow: you approve the exact git commands, one commit per package.

## 7. Risks of the delegation
- **The model changes files it was not given.** Prevention: the prompt names allowed files; the review rejects anything else.
- **A test is weakened to pass** (for example the EXPLAIN tests). Prevention: the prompt forbids it and I read the assertions.
- **Invented figures in the Bulk Mail design.** Prevention: sources and read-dates are required in each row; unsourced numbers are removed.
- **Docker not running:** the model must stop and say so; a result with the database tests skipped is not accepted.
- **Dependabot starts opening pull requests by itself as soon as the file reaches the default branch.** That is the intent, but it is an outward effect; the prompt makes the model say so, and you decide when the file is pushed.

## 8. Not verified
Whether the Antigravity model has web access in your set-up (GP-3 depends on it), whether `V11` is still free when GP-1 runs, and every behaviour of the six indexes under real data volume (GP-1 only proves the planner can use them, not how fast they are).

## 9. Checklist
- [ ] Owner picks packages and order
- [ ] GP-1 and GP-2: prompt pasted, result reviewed, committed
- [ ] GP-3 and GP-4: prompt pasted, result reviewed, committed
- [ ] M3 plan answered; M3.1 done by Claude
- [ ] GP-5 prompt written and handed over
- [ ] GP-6 frontend prompt written after the snapshot is committed
