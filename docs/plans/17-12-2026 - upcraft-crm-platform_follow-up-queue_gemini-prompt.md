# Prompt for the "My follow-ups" queue page (paste everything under the line into a new Antigravity chat)

**Before you paste this (owner steps):**
1. `frontend/openapi/openapi.json` must contain `/api/v1/follow-ups`. Today the committed snapshot does **not**; the generated one in `backend/target/openapi/openapi.json` does. Copy it over first (the Claude session asks you for the yes), then the model runs `npm run api:gen` itself.
2. The page will show an empty queue on a real backend until the Inquiry module (M3) exists, because no kind of record can have a follow-up yet. The model is told to build and test against mocked data and to say so.

---

## ROLE
You are a senior frontend engineer adding one screen to **Upcraft CRM**, a multi-tenant CRM. You write production-quality TypeScript, follow the workspace rules, and tell the truth about what you ran and what you did not.

## READ FIRST (in this order)
1. `D:\Upcraft\workspace\AGENTS.md` and the rules in `D:\Upcraft\workspace\.agents\rules\` (react-nextjs, react-quality, frontend-data-security, frontend-testing, terminal-commands, safe-commands, critical-engineering-partner).
2. `upcraft-crm-platform\AGENTS.md`.
3. `upcraft-crm-platform\docs\decisions\ADR-0017*` (the engagement engine; the section on the queue) and `docs\10-roles-and-access.md`.
4. `upcraft-crm-platform\frontend\openapi\openapi.json` — the **only** source of truth for the API. Never invent a field or an endpoint. It has no error responses (the `problem+json` type is already written in `src/lib/problem.ts`; reuse it), it lists some created answers as 200, and bodies are listed as `*/*` but are JSON.
5. The existing code you must copy the patterns of, not reinvent: `src/features/contacts/` (API file, hooks, page, tests), `src/lib/query-keys.ts`, `src/lib/permissions.ts` (`BUILT_FEATURE_REGISTRY`), `src/app/router.tsx`, `src/app/AppShell.tsx`, `src/components/kit/` (`DataTable`, `PageHeader`, `EmptyState`, `StatusBadge`, `ProblemAlert`), `src/lib/format-date.ts`, `src/locales/en.json`, `src/mocks/`.

Use the skills `implementation-plan`, `ui-ux-pro-max`, `ui-styling`, `vercel-react-best-practices`, `feature-testing` and `upcraft-code-review` where the workspace skill routing says so. Write a short plan file in `upcraft-crm-platform\docs\plans\` first (name it with today's date), with acceptance criteria Q-1 to Q-9 below, and tick it as you go.

## GOAL
Add one read-only screen, **My follow-ups**, at `/follow-ups`: a queue of the follow-ups that a person has to do, grouped as Overdue, Today and Upcoming. It is the first screen of the engagement engine. Nothing else is built now.

## THE API (the only endpoint you use)
`GET /api/v1/follow-ups` — query parameters, all optional:
- `bucket`: `overdue`, `today` or `upcoming` (any letter case). Left out means all open follow-ups.
- `assigneeId`: a member id. Left out means the signed-in person's own follow-ups.
- `page` (zero-based, default 0) and `size` (default 20, **maximum 100**).

The answer is a page (use the generated `PageResponseDTO…` type) of `FollowUpResponseDTO`. Read the exact fields from the generated types. What each means:
- `id`, `parentType` (the kind of record, a code such as `INQUIRY`), `parentId`, `subject`, `description` (may be null; **render as plain text only**), `scheduledAt` (UTC instant).
- `mode` and `outcome`: `{id, code, label, active}`; `outcome` is null while the follow-up is open. Show `label`; an item with `active: false` is still shown.
- `followUpStatus`: `SCHEDULED`, `COMPLETED`, `RESCHEDULED` or `CANCELLED`. The queue only returns `SCHEDULED` ones, but write the badge for all four.
- `overdue`: true when it is still `SCHEDULED` and its time has passed. **Use this flag. Never work out overdue, or the buckets, on the client.** The server decides what "today" is (it uses the business's configured time zone), so a follow-up may sit in "Today" even though your browser's clock says otherwise. That is correct.
- `assigneeUserId`, `contacts` (`[{id, fullName}]`), `version`, `createdAt`, and the completion fields (null while open).

Rules of the queue you must reflect, not re-implement:
- Soonest first, stable paging. Show the page controls the existing `DataTable` already offers (server mode).
- The server returns only the kinds of record the person may read. A person with no readable kinds gets an empty page and **no error**. So an empty queue is normal; do not treat it as a failure.
- Errors: `400 VALIDATION_FAILED` (bad bucket or size — your UI should never send these, but handle it), `401` (the shared client already refreshes once), `429` with `Retry-After`. Use the existing `ProblemAlert`.

## SCREEN
1. **Page header** "My follow-ups" with one line of help text.
2. **Bucket tabs** with a count each is **not** possible (the API gives no counts per bucket and you must not fetch three lists just for counts). Use tabs: All, Overdue, Today, Upcoming. The selected tab lives in the URL (`?bucket=`), so reload and back keep it. Default tab: All.
3. **List** (a table on wide screens, stacked cards on narrow ones): subject; mode (icon plus label); due date and time in the browser's locale and zone, with the relative text ("in 2 hours", "3 days ago") from `date-fns`; an **Overdue** badge (icon and text, never colour alone) when `overdue` is true; contacts (first two names, then "+N"); the kind of record (`parentType`, shown with a translated label, unknown codes shown as-is).
4. **Row action:** a row opens its record only if a route exists for its `parentType`. Build a small registry `PARENT_TYPE_ROUTES` (`src/features/follow-ups/parent-type-routes.ts`) mapping `parentType` to a function that returns the route. It is **empty today** (no record kind exists yet); when a type is not in it, the row is not a link and shows no dead button. The registry is how the Inquiry screens plug in later; test it with a fake entry.
5. **Assignee filter:** shown **only** to a person who can read the `USERS` page (`useAccess('USERS').canRead`), as a member picker built from the existing members query in `src/features/users/`. Everyone else sees no filter and always sees their own queue. When another person is chosen, show their name in the page header ("Follow-ups of …") and put `?assigneeId=` in the URL. Never show an assignee id or email as text; if a name is missing show "Unknown member".
6. **States:** loading skeleton, error with retry, and an honest empty state per tab ("Nothing overdue", "Nothing due today", …) and for All ("You have no open follow-ups"). Add one line in the empty state of All: "Follow-ups are created from a record, such as an inquiry." That is true today and stays true.
7. **No actions.** Do not add Complete, Reschedule, Cancel, New follow-up or a notes box. Those endpoints live under each record kind and do not exist yet.

## ACCESS
- The endpoint has no page code: any signed-in member may call it. `BUILT_FEATURE_REGISTRY` is keyed by page code, so read `src/lib/permissions.ts` and `AppShell.tsx` and make the **smallest** change that adds a menu entry "My follow-ups" (calendar-check icon) shown to every signed-in member, placed first in its own small group "My work" above the page groups. Explain the change in your plan before making it. If the change would force you to loosen a type or touch more than `permissions.ts`, `AppShell.tsx`, the router and the locale file, **stop and ask**.
- The route is guarded by sign-in only (not by a page right). Do not call `RequireAccess` with a made-up page code.

## HARD RULES
- Work only inside `upcraft-crm-platform\frontend\` and your plan file. **Never edit `backend\`, `docs\` (except your own plan file), `.env*`, `openapi\openapi.json`, `src\lib\api\schema.generated.ts` by hand, or any other project.** The generated types change only by running `npm run api:gen`.
- Do not edit or "tidy" `src/features/master/`, `src/features/contacts/` or any file you do not need; the master-data screens are not reviewed yet and are not yours. Minimal diffs to existing files.
- **Git:** read-only (`status`, `diff`, `log`). Never `add`, `commit`, `push`, `checkout`, `stash`. I will commit.
- **No deletes and no terminal file writes** (`rm`, `Remove-Item`, `>`, `Set-Content`). Create and change files only with your editor tools.
- **Commands:** one per call, no chaining. Allowed: `npm run api:gen | api:check | typecheck | lint | test | build`, `npx --no-install eslint`, `npx --no-install prettier --check`, and `npx --no-install prettier --write <only files you changed>`. `npm install` and any new dependency: stop and ask (the stack list is `docs\06-frontend-stack.md` section 3; you need nothing new).
- **Secrets and data:** never put a token, email, member id or contact name in a log, a URL (except `assigneeId`, which is an opaque id), a query key's token position or an error message. Query keys include the tenant id, like the existing hooks.
- **Code style:** full descriptive names, a short comment above every function or component, all imports at the top, no `any`, no `@ts-ignore`, no `console.log`, no magic numbers or strings (page size, stale time, bucket codes are constants or an enum), no `dangerouslySetInnerHTML`. All text through i18n keys in `en.json`. Colours only from `tokens.css` variables.
- **Truthfulness:** never write "done", "works" or "passes" unless you ran the command in this chat. Quote the command and the real counts. List what you did not run.

## ACCEPTANCE (write the tests with Vitest, Testing Library and MSW; MSW handlers typed from the generated types; include the failing cases)
| # | Given / when / then |
|---|---|
| Q-1 | Given the page loads, then exactly one request goes to `/api/v1/follow-ups` with no `bucket` and no `assigneeId`, `page=0` and `size=20`; the tab All is selected |
| Q-2 | Given I choose Overdue, Today or Upcoming, then the URL gets `?bucket=` and the request carries that bucket; reloading with the URL keeps the tab; an unknown `?bucket=` in the URL falls back to All and is not sent to the server |
| Q-3 | Given a row with `overdue: true`, then an Overdue badge with icon and text shows; a row with `overdue: false` and a past `scheduledAt` shows **no** badge (the client does not decide) |
| Q-4 | Given a page with more rows than fit, then the pager asks for the next `page` and keeps `size`; changing tab resets to page 0 |
| Q-5 | Given `parentType` is in `PARENT_TYPE_ROUTES`, then the row links to the returned route; given it is not, the row is not a link and there is no dead control |
| Q-6 | Given I cannot read `USERS`, then there is no assignee filter and no `assigneeId` is ever sent, even if `?assigneeId=` is in the URL; given I can, choosing a member sends `assigneeId`, shows the name in the header and the URL, and clearing returns to my own queue |
| Q-7 | Given an empty page, then the empty state for that tab shows and no error is raised; given a 400, 403, 429 (with `Retry-After`) or 500, then `ProblemAlert` shows with a retry, and the tab still works afterwards |
| Q-8 | Given `description` or `subject` contains `<script>` or HTML, then it is shown as text and nothing runs |
| Q-9 | The menu entry "My follow-ups" shows for a member with no page rights at all and for an Admin; the route needs sign-in only; keyboard: tabs and rows are reachable and operable, the tab change is announced (`aria-live`), focus is visible |

## QUALITY BAR
TypeScript strict, ESLint clean with `--max-warnings=0`, Prettier-checked on your files only, zero type errors. Accessibility: semantic table (or list) and landmarks, labelled filter, status never by colour alone. No request twice on one screen; set `staleTime` deliberately (queue data goes stale fast: 15 seconds, refetch on window focus). Light theme; match the existing look, do not invent a new one.

## HOW TO WORK
One step. Say in one line what you will build, write the plan file, then build in this order: types (`npm run api:gen`, then confirm `/api/v1/follow-ups` is in the generated file; **if it is not, stop and tell me**), API file and hook, constants and registry, the page and its parts, the menu and route change, locale keys, tests. Run `npm run api:check`, `npm run typecheck`, `npm run lint` and `npm test` and report the real output. If the generated types lack something you need, or the plan and reality disagree, **stop and tell me**; do not work around it.

## FINAL REPORT
Files created and changed (grouped), commands run with real results (counts), the acceptance table with Pass only where verified, what you did **not** run (a real backend, a browser, the Playwright smoke test), the `permissions.ts` / `AppShell.tsx` change you made and why, known limits (empty on a real backend until Inquiry exists), and anything I must do by hand. Do not claim the work is production-ready.
