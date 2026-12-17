# My Follow-Ups Queue Frontend — Implementation Plan

- **Date:** 17-12-2026
- **Project:** `upcraft-crm-platform/frontend`
- **Branch:** `claude/zen-rubin-4bdz93`
- **Task level:** T1 (Bounded single-module frontend addition on top of an already-implemented backend endpoint `GET /api/v1/follow-ups`)
- **Specification:** [17-12-2026 - upcraft-crm-platform_follow-up-queue_gemini-prompt.md](file:///d:/Upcraft/workspace/upcraft-crm-platform/docs/plans/17-12-2026%20-%20upcraft-crm-platform_follow-up-queue_gemini-prompt.md)
- **Contract / ADR:** [ADR-0017-engagement-core.md](file:///d:/Upcraft/workspace/upcraft-crm-platform/docs/decisions/ADR-0017-engagement-core.md)

## 1. Problem & Scope

Signed-in CRM team members need a dedicated read-only **My follow-ups** queue at `/follow-ups` backed by `GET /api/v1/follow-ups?bucket=&assigneeId=&page=&size=`. Because the Inquiry and Lead detail screens are not built yet, follow-up actions (create, complete, reschedule, cancel) and deep links to parent records are out of scope; parent links resolve through an empty `PARENT_TYPE_ROUTES` registry so future modules plug in cleanly without changing this page.

## 2. Architecture & Design Decisions

### Menu & Access Design (`permissions.ts`, `AppShell.tsx`, `RouteGuards.tsx`, `router.tsx`)

- **Why not add `FOLLOW_UPS` to `BuiltPageCode` / `BUILT_FEATURE_REGISTRY`?** `BUILT_FEATURE_REGISTRY` and `buildVisibleNavigationGroups()` strictly govern page-code-gated screens backed by `GET /api/v1/pages` and `GET /api/v1/me/access`. Per `ADR-0017`, `GET /api/v1/follow-ups` is an every-member endpoint with no `PageCode` in the permission matrix. Adding a synthetic page code would break the `BuiltPageCode` contract and cause `buildVisibleNavigationGroups()` to hide `/follow-ups` whenever a role lacks that page right.
- **Chosen approach:** Define a typed `PERSONAL_NAVIGATION_GROUPS` (`SignedInNavigationEntry` / `SignedInNavigationGroup`) constant in `src/lib/permissions.ts` with group `MY_WORK` (`"My work"`) and entry `/follow-ups` (`shell.myFollowUps`, `CalendarCheck` icon). Render this group at the top of the sidebar `<nav>` inside `src/app/AppShell.tsx` above the page-gated `navigationGroups`. Protect `/follow-ups` in `src/app/RouteGuards.tsx` only through `ProtectedShellLayout` (authentication + tenant selection) rather than `<RequireAccess>`, so even a signed-in member with zero page rights can open `/follow-ups`.
- **Route search validation:** Define `followUpsRoute` in `src/app/router.tsx` at `/follow-ups` with `validateSearch` reading optional `bucket` (`All` / `overdue` / `today` / `upcoming`) and `assigneeId` strings so filter state round-trips cleanly in the URL without storing PII or search text.

### API, Security & State

- `src/features/follow-ups/follow-ups-api.ts`: Uses generated `apiClient.GET('/api/v1/follow-ups', ...)` types and validates the payload with Zod (`z.object`), treating `description`, `outcome`, `completedAt`, `completedByUserId`, and `completionNote` as `.nullable().optional()` at runtime so null server values on scheduled items never fail parsing.
- `src/features/follow-ups/useFollowUps.ts`: Uses tenant-scoped keys (`queryKeys.followUpQueue(tenantId, filters)`), `staleTime: 15_000`, and `refetchOnWindowFocus: true`. Member lookup via `useMembersQuery` runs only when `useAccess('USERS').canRead` is true (`enabled` gate / conditional call).
- **XSS & Styling:** Render `subject`, `description`, `mode.label`, `outcome.label`, and contact names purely as React text nodes (no `dangerouslySetInnerHTML`). Derive the `Overdue` badge strictly from server `overdue === true` with an icon + text (`AlertTriangle` + `"Overdue"`), and use semantic tokens from `tokens.css`.

### Files to Create & Modify

- **Create:** `src/features/follow-ups/follow-up-constants.ts`
- **Create:** `src/features/follow-ups/parent-type-routes.ts`
- **Create:** `src/features/follow-ups/follow-ups-api.ts`
- **Create:** `src/features/follow-ups/useFollowUps.ts`
- **Create:** `src/features/follow-ups/FollowUpsPage.tsx`
- **Create:** `src/features/follow-ups/__tests__/follow-ups-page.test.tsx`
- **Modify:** `src/lib/query-keys.ts`, `src/lib/permissions.ts`, `src/app/AppShell.tsx`, `src/app/RouteGuards.tsx`, `src/app/router.tsx`, `src/locales/en.json`, `src/mocks/fixtures.ts`, `src/mocks/handlers.ts`, `src/test/a11y.test.tsx`

## 3. Acceptance Criteria

- [ ] **Q-1** Given the page loads, then exactly one request goes to `/api/v1/follow-ups` with no `bucket` and no `assigneeId`, `page=0` and `size=20`; the tab All is selected.
- [ ] **Q-2** Given I choose Overdue, Today or Upcoming, then the URL gets `?bucket=` and the request carries that bucket; reloading with the URL keeps the tab; an unknown `?bucket=` in the URL falls back to All and is not sent to the server.
- [ ] **Q-3** Given a row with `overdue: true`, then an Overdue badge with icon and text shows; a row with `overdue: false` and a past `scheduledAt` shows no badge (the client does not decide).
- [ ] **Q-4** Given a page with more rows than fit, then the pager asks for the next `page` and keeps `size`; changing tab resets to page 0.
- [ ] **Q-5** Given `parentType` is in `PARENT_TYPE_ROUTES`, then the row links to the returned route; given it is not, the row is not a link and there is no dead control.
- [ ] **Q-6** Given I cannot read `USERS`, then there is no assignee filter and no `assigneeId` is ever sent, even if `?assigneeId=` is in the URL; given I can, choosing a member sends `assigneeId`, shows the name in the header and the URL, and clearing returns to my own queue.
- [ ] **Q-7** Given an empty page, then the empty state for that tab shows and no error is raised; given a 400, 403, 429 (with `Retry-After`) or 500, then `ProblemAlert` shows with a retry, and the tab still works afterwards.
- [ ] **Q-8** Given `description` or `subject` contains `<script>` or HTML, then it is shown as text and nothing runs.
- [ ] **Q-9** The menu entry "My follow-ups" shows for a member with no page rights at all and for an Admin; the route needs sign-in only; keyboard: tabs and rows are reachable and operable, the tab change is announced (`aria-live`), focus is visible.
