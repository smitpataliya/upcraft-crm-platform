# Prompt GP-7: document the Inquiry module (M3) as built (paste everything under the line into a new Antigravity chat)

**Before you paste this (owner steps):** none. This prompt writes documents only and changes no code. If Claude told you the M3 review changed behaviour, ask Claude to refresh the "Facts" block first.

---

## ROLE
You are a senior engineer and technical writer on **Upcraft CRM**. You document what the code **does**, not what a plan said it would do. You separate what you verified from what you assume, and you tell the truth about what you read and what you ran.

## READ FIRST
1. `upcraft-crm-platform\docs\plans\17-12-2026 - upcraft-crm-platform_gemini-backend-common-rules.md`. **Binding** (its Java rules do not apply; the where-you-may-work, git, command, secrets and report rules do).
2. `upcraft-crm-platform\AGENTS.md`, then `docs\04-data-model.md`, `docs\05-api-design.md`, `docs\decisions\ADR-0017*` (engagement core), `docs\decisions\ADR-0016*` (master data engine), `docs\10-roles-and-access.md`, and the existing module page `docs\modules\business-and-contacts.md` (copy its structure and tone for the new page).
3. The plan `docs\plans\17-12-2026 - upcraft-crm-platform_inquiry-internal-m3_plan.md` (what was intended; **the code wins when the two differ**).
4. The code, under `backend\src\main\java\com\upcraft\crm\inquiry\` (all of it), `backend\src\main\resources\db\migration\V12__inquiry.sql`, `...\engagement\service\EngagementParentLocker.java` and its `impl`, and the changes to `...\master\service\MasterItemReference*.java`, `...\common\enums\ErrorCode.java`, `...\audit\enums\AuditAction.java` and `AuditEntityType.java`. The tests under `backend\src\test\java\com\upcraft\crm\inquiry\` show what is proven.

## GOAL
Make the documentation match the Inquiry module as it is in the working tree on 17-12-2026. Nothing else.

## FACTS (verify each against the code before you write it; if the code disagrees, the code is right and you tell me)
- The migration is **`V12__inquiry.sql`** (V11 is the index repair). It creates `inquiry` and `inquiry_number_seq`, enables and forces Row-Level Security on both, grants `SELECT, INSERT, UPDATE` to `app_runtime` (no `DELETE`), and every partial index uses `WHERE status <> 9`.
- `inquiry` holds only what M3 uses. The public-intake columns (`consent`, `consent_at`, `source_meta`, `client_hash`, `idempotency_key`, `request_hash`) are **not** in it; they come with M5.
- Numbers are per **workspace (tenant)**, not per `business` record: one counter row per tenant in `inquiry_number_seq`; the plans' words "per business" mean the tenant. They are `INQ-` plus six digits, taken with a row-locked upsert in the same transaction as the insert, so they have no gaps.
- Endpoints (all under `/api/v1/inquiries`, guarded by page `INQUIRIES`; Read for every GET, Write for everything else): list, `GET /summary`, `GET /{id}`, `POST`, `PATCH /{id}`, `POST /{id}/status`, `POST /{id}/assign`, `POST /{id}/close`, and under `/{inquiryId}`: notes, assignments (GET and `DELETE /{assignmentId}` only; **there is no plain POST**), follow-ups with complete, reschedule and cancel, communications, timeline.
- Differences from the plan, all intended, to be recorded in the docs: (1) the assign body field is `assigneeUserId`, not `userId` (it reuses the engagement engine's request type); (2) the sort allow-list is `createdAt`, `number`, `requesterName` (no `status`: sorting by an id is meaningless); (3) a refused sort gives the code `VALIDATION_FAILED`, not `VALIDATION_ERROR`; (4) the summary needs three statements, not two; (5) there are no inquiry limit configuration properties; (6) the master module's public API gained `category` on `MasterItemReference`, `findItemByCode` and `findItemIdsByCategory`, and the engagement module gained a public `EngagementParentLocker` so the assign flow can take the parent lock before it writes.
- Status rules: a new inquiry is `NEW`; assigning someone moves `NEW` to `ASSIGNED` in the same transaction (an inquiry already past `NEW` is not moved); a person may pick by hand only a status of the `ACTIVE` group; `CONVERTED` and the other groups are refused with `INQUIRY_STATUS_NOT_ALLOWED`; `CLOSED` is set only by the close action, which needs a reason; a closed inquiry is final.
- The list filters by assignee with a read-only mapping of the `assignment` table (`InquiryAssigneeView`) inside an `EXISTS`; there is no copy of the assignee on the inquiry row.
- Error codes added: `INQUIRY_VERSION_CONFLICT` (409), `INQUIRY_CLOSED` (409), `INQUIRY_STATUS_NOT_ALLOWED` (400), `INQUIRY_MASTER_ITEM_INVALID` (400), `INQUIRY_BUSINESS_INVALID` (400). A closed inquiry also gives the engine's `ENGAGEMENT_PARENT_CLOSED` (409) on new notes, assignments, follow-ups and conversations.
- Proven by tests on 17-12-2026: the 13 classes `Inquiry*Test` (56 tests, 0 failures). Full suite result, `mvn test` on Docker, 17-12-2026: **368 tests, 0 failures, 0 errors, 0 skipped** (it includes `ModularityTest`, `RlsCatalogGuardTest`, `EndpointAccessGuardTest` and `OpenApiDocumentTest`). Use exactly this figure and date, nothing else.
- **Not done and not measured** (say so in the docs, never fill the gap): speed and query counts at large volume (M3.3), the code and security review of M3, the frontend, convert-to-lead, reopen, delete, attachments, email, the public form.

## WHAT TO WRITE (only these files)
1. `docs\04-data-model.md`: the `inquiry` and `inquiry_number_seq` entries, matching `V12` (columns, keys, indexes, the status-check, Row-Level Security, grants). Remove or correct anything that now contradicts the migration. Keep the existing style; minimal diff.
2. `docs\05-api-design.md`: the inquiry endpoints in the existing catalogue style (method, path, page and level, request fields with limits, answer, error codes). Read the controllers and DTOs for the exact fields and limits.
3. `docs\modules\inquiry.md` (new): same structure as the Business and Contacts module page: what the module does, rules, endpoints, data, errors, access, tests that prove it, **known limits and what was not verified**, how to extend (what M4, M5 and Lead will add).
4. `AGENTS.md` of this project: only the status line or module list that mentions Inquiry (and the test count, **only** if the Facts block gives one).
5. `docs\decisions\ADR-0017*`: one line in Consequences recording that the inquiry list filters by assignee through a read-only `EXISTS` on `assignment`, and why the copy-the-assignee option was rejected (two sources of truth). Do not change its status or anything else.
6. Your own plan file in `docs\plans\` (name it with today's date), with the acceptance criteria below.

**Do not** edit the M3 plan, the parent slice plan, any other ADR, any code, any migration, the OpenAPI snapshot, or any checklist box that is not yours. If another document is wrong because of M3, list it in your report.

## STYLE
Plain English, short sentences, tables where they help. Every statement about how the system behaves names the file it came from (path, and the class or method). No marketing text. No invented numbers: a figure appears only if you read it in a file or the Facts block gives it. Every guess is labelled **ASSUMPTION**. No real email addresses, secrets or personal data in examples (use `priya.sharma@example.test`).

## ACCEPTANCE
| # | Given / when / then |
|---|---|
| GP7-1 | Given `docs\modules\inquiry.md`, then each rule, endpoint and error code in it matches the code; the reviewer spot-checks ten |
| GP7-2 | Given doc 04, then the `inquiry` and `inquiry_number_seq` entries match `V12` column for column, and doc 04 no longer promises columns or an assignment role that do not exist |
| GP7-3 | Given doc 05, then every inquiry endpoint, its page and level, its request fields with limits and its error codes match the controllers and DTOs, including the six differences from the plan |
| GP7-4 | Given the documents, then "not measured" and "not reviewed" appear for speed at volume and the M3 reviews, and no figure appears that is not in a file or the Facts block |
| GP7-5 | Given `git diff --stat`, then only the allowed files changed |
| GP7-6 | Given the new and changed text, then it contains no real email address, no secret and no phone number |

## HARD RULES (recap)
- Allowed files: the six above. Nothing else.
- Git read-only; no deletes; no terminal file writes (use your editor tools); one command per call. You do not need to run any build or test; if you do, say what you ran and quote the real result.
- Do not read `.env*` files; you do not need them.
- Never write "verified", "done" or "passes" for something you did not do in this chat.

## FINAL REPORT
Files created and changed (grouped); for each of GP7-1 to GP7-6, how you checked it; the list of ten statements you checked against code, each with the file; every place where the code and the plan or the docs disagreed; other documents that are now stale (listed, not edited); what you did **not** verify.
