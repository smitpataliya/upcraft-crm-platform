# Prompt GP-6: the Inquiry screens (paste everything under the line into a new Antigravity chat)

**Before you paste this (owner steps):**
1. **Done on 17-12-2026 (Claude, with the owner's yes):** `frontend/openapi/openapi.json` now contains the 17 `/api/v1/inquiries` paths (49 paths in all), and `src/lib/api/schema.generated.ts` was regenerated with `npm run api:gen`. `api:check`, `typecheck` and the 217 existing tests pass. Both files are uncommitted; the model still runs `npm run api:gen` once to confirm (it changes nothing).
2. The screens are built and tested against mocked data (MSW). No real backend or browser is used. The model must say so in its report.

---

## ROLE
You are a senior frontend engineer adding the first record screens of the engagement engine to **Upcraft CRM**, a multi-tenant CRM. You write production-quality TypeScript, follow the workspace rules, and tell the truth about what you ran and what you did not.

## READ FIRST (in this order)
1. `D:\Upcraft\workspace\AGENTS.md` and the rules in `D:\Upcraft\workspace\.agents\rules\` (react-nextjs, react-quality, frontend-data-security, frontend-testing, terminal-commands, safe-commands, critical-engineering-partner).
2. `upcraft-crm-platform\AGENTS.md`, `docs\decisions\ADR-0017*` (engagement core), `docs\decisions\ADR-0016*` (master data), `docs\10-roles-and-access.md`, and `docs\modules\inquiry.md` if it exists (another chat may be writing it; if it does not exist yet, ignore it).
3. `upcraft-crm-platform\frontend\openapi\openapi.json`: the **only** source of truth for the API. Never invent a field or an endpoint. It has no error responses (the `problem+json` type is already in `src/lib/problem.ts`; reuse it), it may list a created answer as 200, and bodies are listed as `*/*` but are JSON.
4. The code whose patterns you copy, not reinvent: `src/features/businesses/` (list page, detail page, forms, hooks), `src/features/contacts/`, `src/features/follow-ups/` (including `parent-type-routes.ts` and its test), `src/features/master/`, `src/features/users/`, `src/lib/query-keys.ts`, `src/lib/permissions.ts` (`BUILT_FEATURE_REGISTRY`), `src/app/router.tsx`, `src/app/AppShell.tsx`, `src/app/RouteGuards.tsx`, `src/components/kit/` (`DataTable`, `PageHeader`, `EmptyState`, `StatusBadge`, `ProblemAlert`, `ConfirmDialog`, `FormField`, `RequireAccess`, `ToastViewport`), `src/lib/format-date.ts`, `src/locales/en.json`, `src/mocks/`.

Use the skills `implementation-plan`, `ui-ux-pro-max`, `ui-styling`, `vercel-react-best-practices`, `feature-testing` and `upcraft-code-review` where the workspace skill routing says so. Write a plan file in `upcraft-crm-platform\docs\plans\` first (today's date, name `..._inquiry-frontend_plan.md`) with the acceptance criteria below, and tick it as you go. Because this is a large task, build it in the **four steps** at the end and report after each; stop between steps only if something is wrong.

## GOAL
Add the Inquiry feature: a list at `/inquiries` and a detail page at `/inquiries/:inquiryId`, with create, edit, change status, assign, close, and the engagement panel (notes, assignments, follow-ups, conversations, timeline). Also make the "My follow-ups" queue link to an inquiry. Nothing else is built now.

## WHAT THE SERVER DECIDES (reflect it, never re-implement it)
The server owns these rules. Your UI shows the server's answer and handles its errors; it does not compute them:
- **Status groups.** Each status has a `category`: `OPEN`, `ACTIVE`, `CONVERTED` or `CLOSED`. Never test a status by its label. A person may pick **by hand only a status whose category is `ACTIVE`**; so the "Change status" picker lists the active items of the master list `INQUIRY_STATUS` with `category === 'ACTIVE'` and nothing else. `NEW` is set at create, `ASSIGNED` by assigning, `CLOSED` by the Close action; `CONVERTED` is not available in this release.
- **Closed is final.** A closed inquiry has `closedAt`, `closedByUserId`, `closedReason`. No status change, no second close, no edit, no assignment, no new note, follow-up or conversation. Show a "Closed" banner with the reason and hide every change action. If the server still answers 409 (`INQUIRY_CLOSED` or `ENGAGEMENT_PARENT_CLOSED`), refetch the inquiry and show the banner; do not show a raw error.
- **Access.** The page code is `INQUIRIES`. Read allows the list, the detail, the summary and every engagement read. Write is needed for create, edit, status, assign, close and every engagement change. Hide (do not just disable) what the person may not do. The server still refuses with 403; handle it with `ProblemAlert`.
- **Versions.** Edit, status and close send the `version` last read. A stale one gives `409 INQUIRY_VERSION_CONFLICT`: show "This inquiry changed since you opened it", a Reload button that refetches, and keep what the person typed in the form.
- **Numbers and dates** come from the server (`number` like `INQ-000042`; instants in UTC). Format dates only with the existing helper.

## THE API
All under `/api/v1`. Read the exact field names, optionality and enums from the generated types; the lists below say what each thing means.

**Inquiries**
- `GET /inquiries` — optional query parameters: `status` (a status item id), `category` (`OPEN`, `ACTIVE`, `CONVERTED`, `CLOSED`), `q` (text), `assigneeId` (a member id), `from` and `to` (instants), `page` (zero-based), `size` (default 20, **maximum 100**), `sortBy` (**only** `createdAt`, `number`, `requesterName`), `sortDirection` (`ASC` or `DESC`; default newest first). Answer: a page of inquiries. `q` matches the requester name, subject and company anywhere in the text, and the number and email from the start.
- `GET /inquiries/summary` — `totalCount`, `statusCounts` (`statusItemId`, `code`, `label`, `category`, `inquiryCount`; only statuses that have inquiries) and `categoryCounts` (`category`, `inquiryCount`). No counts exist for a status nobody uses; treat a missing category as zero.
- `GET /inquiries/{id}` — one inquiry: `id`, `number`, `source`, `requesterName`, `requesterEmail`, `requesterPhone` (nullable), `companyName` (nullable), `businessId` and `businessName` (nullable), `queryType` (`id`, `code`, `label`), `status` (`id`, `code`, `label`, `category`), `subject`, `message`, `closedAt`, `closedByUserId`, `closedReason`, `createdAt`, `updatedAt`, `version`.
- `POST /inquiries` — `requesterName` (required, at most 200), `requesterEmail` (required, valid, at most 254), `requesterPhone` (at most 40), `companyName` (at most 200), `businessId` (optional), `queryTypeItemId` (required), `subject` (required, at most 200), `message` (required, at most 5000, line breaks allowed). Answer 201 with the inquiry. The server stores the email in lower case.
- `PATCH /inquiries/{id}` — only `businessId` (empty clears the link), `queryTypeItemId` (required), `companyName` (empty clears it) and `version` (required). The requester's details, the subject and the message **cannot be changed**: show them as read-only text.
- `POST /inquiries/{id}/status` — `statusItemId`, `version`. `POST /inquiries/{id}/assign` — `assigneeUserId` (adds that person and, if the inquiry is still `NEW`, moves it to `ASSIGNED`; it returns the inquiry). `POST /inquiries/{id}/close` — `reason` (required, 1 to 500 characters), `version`.

**Engagement (all under `/inquiries/{inquiryId}`)**: `notes` (GET, POST), `assignments` (GET, and `DELETE /{assignmentId}`; **there is no POST here**, assigning is the `assign` action above), `follow-ups` (GET, POST, PATCH `/{id}`, and POST `/{id}/complete`, `/{id}/reschedule`, `/{id}/cancel`), `communications` (GET, POST, PATCH, DELETE), `timeline` (GET, cursor paging). Read the generated types for each body. Free text from users (notes, descriptions, subjects, the message) is shown as plain text only.

**Master lists** (any signed-in member may read): `GET /masters/INQUIRY_STATUS/items?active=true` and `GET /masters/INQUIRY_QUERY_TYPE/items?active=true`. Follow-up modes and communication types come from their own lists, as the generated types and the backend plan show; read how `src/features/master/` fetches lists and reuse it.

**Other lookups:** businesses for the link picker from the existing businesses API (active only, search by name; reuse the picker or hook the contacts form already uses if there is one). Members for the assignee filter and the Assign action from `GET /members`, which needs **Read on the `USERS` page**.

**Error codes you must handle** (problem+json `code`): `VALIDATION_FAILED` (show field messages), `INQUIRY_VERSION_CONFLICT` (409), `INQUIRY_CLOSED` (409), `ENGAGEMENT_PARENT_CLOSED` (409), `INQUIRY_STATUS_NOT_ALLOWED` (400), `INQUIRY_MASTER_ITEM_INVALID` (400; the chosen item was deactivated: refetch the lists), `INQUIRY_BUSINESS_INVALID` (400; the business is unknown, inactive or not yours: tell the person to pick another), `ENGAGEMENT_ASSIGNEE_ALREADY_ASSIGNED` (409), `ENGAGEMENT_ASSIGNEE_INVALID` (400), `ACCESS_DENIED` (403), 404 for an unknown inquiry (show the existing not-found page), 429 with `Retry-After`. Use `ProblemAlert` and the existing toast for the rest.

## SCREENS
**1. List `/inquiries`** (guard: `RequireAccess` page `INQUIRIES`, Read).
- Header "Inquiries"; a "New inquiry" button only with Write.
- **Status tiles** from `/summary`: one tile for All (`totalCount`) and one per category (Open, Active, Converted, Closed) with its count. Clicking a tile sets `?category=` (All clears it). Below them, small chips for each status in `statusCounts` (label and count); clicking sets `?status=`. Tile and chip are real buttons with `aria-pressed`; a category and a status together are allowed.
- **Filters:** a search box for `q` (debounced, in the URL as `?q=`), a date range (`from`, `to`), and an assignee filter shown **only** to a person who can read `USERS` (member picker; never show an id or an email as text; a missing name shows "Unknown member"). The whole filter state, `page`, `sortBy` and `sortDirection` live in the URL so reload and back keep them. An unknown value in the URL (for example `sortBy=status`) falls back to the default and is not sent.
- **Table** (stacked cards on narrow screens), server-paged with the existing `DataTable` in server mode: number, requester name, subject, query type, status badge (icon and text, never colour alone), company or linked business name, created (relative text and full date), assignees are **not** shown (the list has no assignee data; do not fetch one request per row). Sort headers only for the three allowed fields. Row click opens the detail.
- **States:** loading skeleton, error with retry, an honest empty state ("No inquiries yet" with the New button when Write, otherwise just the text; and "No inquiries match these filters" with a Clear filters button).

**2. Create** (a dialog or a page, as the businesses screens do): the fields above with the limits, client-side validation that **mirrors** the limits (the server is still the authority), query type from the active master list (required; default to nothing), business link optional. On 201 go to the new detail page. Keep what was typed on any error. Never put the requester's name, email or message in a URL, a log, a toast or a query key.

**3. Detail `/inquiries/:inquiryId`** (guard: Read).
- Header: the number, the status badge, the query type; the Closed banner when closed.
- A details card: requester name, email (`mailto:` link only if the existing `safe-url` helper allows it), phone, company, the subject, the message (plain text, line breaks kept, long text wraps), created and updated times, and the linked business as a link to its detail page when the person can read `BUSINESSES`, plain text otherwise.
- **Edit** (Write, not closed): business link, query type, company name. Disabled Save until something changed; sends `version`; on success replace the cached inquiry with the answer.
- **Actions** (Write, not closed): **Change status** (picker of ACTIVE items), **Assign** (shown only if the person can read `USERS`; a member picker; on success the inquiry and the assignments refetch), **Close** (a dialog with a required reason, at most 500 characters, a `ConfirmDialog` style confirmation). After Close, the actions disappear.
- **Engagement panel** (tabs or sections: Notes, People, Follow-ups, Conversations, Timeline). Build it as a small component set under `src/features/engagement/`, taking only the base path (`/inquiries/{id}`) and the permissions as props, because the same engine will serve Leads and Deals later; do **not** add any other abstraction. Notes: list and add. People: list assigned people (name, not ids), remove with confirmation (Write). Follow-ups: list with status and an Overdue flag from the server's `overdue` field (never computed on the client), add, complete, reschedule, cancel. Conversations: list and add; edit and delete as the API allows. Timeline: newest first, "Load more" with the server's cursor, event types shown with translated labels (unknown codes shown as-is). All lists are plain text.
- Write actions on the panel are hidden for Read-only and for a closed inquiry.

**4. Wiring:** (a) the menu entry "Inquiries" through `BUILT_FEATURE_REGISTRY` in `src/lib/permissions.ts`, in its page group, with the smallest change that works; explain it in your plan before making it, and if it would force you to loosen a type or touch more than `permissions.ts`, `AppShell.tsx`, the router and the locale file, **stop and ask**; (b) register `INQUIRY` in `src/features/follow-ups/parent-type-routes.ts` as `(parentId) => /inquiries/${parentId}` so a follow-up in the queue opens its inquiry. **The existing follow-up queue test uses `INQUIRY` as its "not registered" example; change that test to use a made-up type code such as `UNREGISTERED_KIND`, keep its meaning, and say so in your report.**

## HARD RULES
- Work only inside `upcraft-crm-platform\frontend\` and your plan file. **Never edit `backend\`, `docs\` (except your own plan file), `.env*`, `openapi\openapi.json`, `src\lib\api\schema.generated.ts` by hand, or any other project.** Generated types change only by running `npm run api:gen`.
- Do not edit or tidy files you do not need (`src/features/master/`, `src/features/contacts/` and the others are patterns to copy, not to change). Minimal diffs to existing files.
- **Git:** read-only (`status`, `diff`, `log`). Never `add`, `commit`, `push`, `checkout`, `stash`. I commit.
- **No deletes and no terminal file writes** (`rm`, `Remove-Item`, `>`, `Set-Content`). Create and change files only with your editor tools.
- **Commands:** one per call, no chaining. Allowed: `npm run api:gen | api:check | typecheck | lint | test | build`, `npx --no-install eslint`, `npx --no-install prettier --check`, and `npx --no-install prettier --write <only files you changed>`. `npm install` or any new dependency: stop and ask (you need nothing new; the stack is in `docs\06-frontend-stack.md` section 3).
- **Secrets and personal data:** the requester's name, email, phone and message, member ids, tokens and business names never go in a log, a URL (except the opaque ids `assigneeId`, `status` and `inquiryId`), a query key's token position, a toast or an error message. Query keys include the tenant id, like the existing hooks.
- **Code style:** full descriptive names, a short comment above every function or component, all imports at the top, no `any`, no `@ts-ignore`, no `console.log`, no magic numbers or strings (page size, limits, stale time, category codes, sort fields are constants or enums), no `dangerouslySetInnerHTML`. All text through i18n keys in `en.json`. Colours only from `tokens.css` variables. Light theme; match the existing look.
- **Truthfulness:** never write "done", "works" or "passes" unless you ran the command in this chat. Quote the command and the real counts. List what you did not run.

## ACCEPTANCE (Vitest, Testing Library and MSW; handlers typed from the generated types; include the failing cases)
| # | Given / when / then |
|---|---|
| IQF-1 | Given the list loads, then one request goes to `/api/v1/inquiries` with `page=0&size=20` and no other filter, and one to `/api/v1/inquiries/summary`; tiles show the totals |
| IQF-2 | Given I click the Active tile or a status chip, then the URL gets `?category=` or `?status=` and the request carries it; reloading with the URL keeps it; an unknown `?sortBy=` or `?category=` falls back to the default and is not sent |
| IQF-3 | Given I type in search, then after the debounce one request carries `q`; a search with `%` or `_` is sent as typed |
| IQF-4 | Given I cannot read `USERS`, then there is no assignee filter and no `assigneeId` is ever sent, even if it is in the URL; given I can, choosing a member sends it and clearing removes it |
| IQF-5 | Given Write, then New inquiry opens the form; invalid input (empty name, bad email, 201-character company, 5001-character message, no query type) shows messages and sends nothing; a valid one posts and opens the new detail; given Read only, there is no New button |
| IQF-6 | Given a `400 VALIDATION_FAILED`, `INQUIRY_BUSINESS_INVALID` or `INQUIRY_MASTER_ITEM_INVALID` on create or edit, then the right message shows and what was typed stays |
| IQF-7 | Given the detail, then requester fields and the message are read-only text, `<script>` or HTML in any text shows as text and nothing runs |
| IQF-8 | Given an edit, then Save sends only the three editable fields and `version`; on `409 INQUIRY_VERSION_CONFLICT` the conflict message and a Reload button show and the typed values stay |
| IQF-9 | Given Change status, then only items with category `ACTIVE` are offered; choosing one posts `statusItemId` and `version` and the badge updates from the answer |
| IQF-10 | Given Assign, then it is shown only with Write and Read on `USERS`; on success the inquiry shows `ASSIGNED` from the answer and the assignments refetch; `ENGAGEMENT_ASSIGNEE_ALREADY_ASSIGNED` shows a clear message |
| IQF-11 | Given Close, then the reason is required (1 to 500 characters); success shows the Closed banner with the reason and hides every change action, including the panel's add buttons; a 409 `INQUIRY_CLOSED` from any action refetches and shows the banner |
| IQF-12 | Given the engagement panel, then notes, follow-ups (the Overdue flag comes only from the server field, a past `scheduledAt` with `overdue: false` shows no flag), conversations, people and the timeline (cursor "Load more") work against mocked answers; Read-only sees no add, edit or remove controls |
| IQF-13 | Given a role with no `INQUIRIES` right, then the route shows the forbidden page and the menu entry is absent; a Read-only role sees the menu entry and no write control |
| IQF-14 | Given a follow-up of kind `INQUIRY` in the queue, then its subject links to `/inquiries/{id}`; the old "no route" test uses `UNREGISTERED_KIND` and still passes |
| IQF-15 | Keyboard and screen reader: tiles, chips, tabs, table rows, dialogs and the status picker are reachable and operable, focus returns to the trigger when a dialog closes, status and tab changes are announced (`aria-live`), no status is shown by colour alone |

## QUALITY BAR
TypeScript strict, ESLint clean with `--max-warnings=0`, Prettier-checked on your files only, zero type errors, the whole existing suite still passing. No request twice on one screen; `staleTime` set deliberately (summary and list 15 seconds, master lists longer). Never one request per row.

## HOW TO WORK (four steps; report after each)
1. **Types and list:** `npm run api:gen`, then confirm `/api/v1/inquiries`, `/api/v1/inquiries/summary` and the engagement paths are in the generated file; **if they are not, stop and tell me**. API file, hooks, constants, list page, menu and route, locale keys, tests IQF-1 to IQF-4, IQF-13.
2. **Create and detail:** form, detail page, edit, tests IQF-5 to IQF-8.
3. **Workflow actions:** status, assign, close, tests IQF-9 to IQF-11.
4. **Engagement panel and wiring:** the panel, the registry entry and the changed follow-up test, tests IQF-12, IQF-14, IQF-15. Then run `npm run api:check`, `typecheck`, `lint`, `test` and `build` and report the real output.

If the generated types lack something you need, or this prompt and reality disagree, **stop and tell me**; do not work around it.

## FINAL REPORT
Files created and changed (grouped); the commands run with real results (counts); the acceptance table with Pass only where verified; what you did **not** run (a real backend, a browser, the Playwright smoke test); the `permissions.ts` and `AppShell.tsx` change and why; the follow-up test you changed and why; known limits (people without Read on `USERS` cannot assign, because the member list needs that right; no assignee column in the list; no convert-to-lead, reopen or delete); and anything I must do by hand. Do not claim the work is production-ready.
