# upcraft-crm-platform — Inquiry Frontend Implementation Plan

- **Date:** 17-12-2026
- **Project:** `upcraft-crm-platform/frontend`
- **Task level:** T2 (Cross-feature frontend module: OpenAPI types, routing/permissions, server-paged URL-synced Inquiry list + summary tiles, create/detail/edit, workflow actions, reusable `src/features/engagement/` panel, `follow-ups` route wiring, MSW tests, and axe-core checks)
- **Rules & Contract:** [openapi.json](file:///d:/Upcraft/workspace/upcraft-crm-platform/frontend/openapi/openapi.json), [schema.generated.ts](file:///d:/Upcraft/workspace/upcraft-crm-platform/frontend/src/lib/api/schema.generated.ts), [ADR-0016](file:///d:/Upcraft/workspace/upcraft-crm-platform/docs/decisions/ADR-0016-master-data-engine.md), [ADR-0017](file:///d:/Upcraft/workspace/upcraft-crm-platform/docs/decisions/ADR-0017-engagement-core.md), [10-roles-and-access.md](file:///d:/Upcraft/workspace/upcraft-crm-platform/docs/10-roles-and-access.md)

## 1. Confirmed Understanding & Key Checks

- **`npm run api:gen` check:** Ran cleanly (`openapi/openapi.json -> src/lib/api/schema.generated.ts`). Confirmed all required paths exist: `/api/v1/inquiries`, `/api/v1/inquiries/summary`, `/api/v1/inquiries/{inquiryId}`, `/status`, `/assign`, `/close`, `/notes`, `/assignments`, `/assignments/{assignmentId}`, `/follow-ups`, `/follow-ups/{followUpId}` (+ `/complete`, `/reschedule`, `/cancel`), `/communications`, `/communications/{communicationLogId}`, and `/timeline`.
- **URL safety check (`src/lib/safe-url.ts`):** `toSafeHttpUrl` allows only `http:` and `https:`. Therefore `requesterEmail` on Inquiry detail is rendered as **plain text** (no `mailto:` link).
- **Menu & Routing Wiring (`src/lib/permissions.ts`, `RouteGuards.tsx`, `router.tsx`, `en.json`):**
  - Add `'INQUIRIES'` to `BuiltPageCode`, `'/inquiries'` to `BuiltPagePath`, and `INQUIRIES` entry (`pageCode: 'INQUIRIES'`, `to: '/inquiries'`, `labelKey: 'shell.pages.INQUIRIES'`, `icon: Inbox`) to `BUILT_FEATURE_REGISTRY` in `src/lib/permissions.ts`.
  - No changes needed in `AppShell.tsx`: `AppShell` already highlights any active route matching `entry.to` or `${entry.to}/`, and `buildVisibleNavigationGroups()` intersects `GET /api/v1/pages` (`group: 'CRM'`) with `GET /api/v1/me/access`.
  - Wrap `/inquiries` and `/inquiries/$inquiryId` in `<RequireAccess pageCode="INQUIRIES">` inside `src/app/RouteGuards.tsx` and register them in `src/app/router.tsx`.
- **Server-owned rules:**
  - `Change status` offers only active items from `INQUIRY_STATUS` with `category === 'ACTIVE'`.
  - Closed inquiry (`status.category === 'CLOSED'` or `closedAt != null`) shows the Closed banner with `closedReason` and hides all write actions (edit, status, assign, close, and all engagement panel writes). `409 INQUIRY_CLOSED` or `409 ENGAGEMENT_PARENT_CLOSED` refetches the inquiry and shows the Closed banner.
  - `409 INQUIRY_VERSION_CONFLICT` preserves typed form fields and displays `"This inquiry changed since you opened it"` with a `Reload` button.
  - `400 INQUIRY_MASTER_ITEM_INVALID` refetches active master lists and tells the user to pick another item; `400 INQUIRY_BUSINESS_INVALID` prompts picking another business.
  - Overdue badge in Follow-ups reads strictly from `item.overdue === true`.

## 2. Four-Step Build Plan

1. **Step 1 — Types, API, Hooks, List Screen, Route/Nav, Tests (`IQF-1`..`IQF-4`, `IQF-13`):**
   - `src/lib/query-keys.ts`, `src/lib/permissions.ts`, `src/app/RouteGuards.tsx`, `src/app/router.tsx`, `src/locales/en.json`, `src/mocks/fixtures.ts`, `src/mocks/handlers.ts`
   - `src/features/inquiries/inquiry-constants.ts`, `inquiries-api.ts`, `useInquiries.ts`, `InquiryStatusBadge.tsx`, `InquiriesPage.tsx`
   - `src/features/inquiries/__tests__/inquiries-list.test.tsx`
2. **Step 2 — Create Dialog, Detail Page, Edit Form, Tests (`IQF-5`..`IQF-8`):**
   - `src/features/inquiries/inquiry-form-schema.ts`, `InquiryCreateDialog.tsx`, `InquiryDetailPage.tsx`
   - `src/features/inquiries/__tests__/inquiry-detail-edit.test.tsx`
3. **Step 3 — Workflow Actions (Status, Assign, Close), Tests (`IQF-9`..`IQF-11`):**
   - `src/features/inquiries/InquiryWorkflowActions.tsx`, `CloseInquiryDialog.tsx`, integration in `InquiryDetailPage.tsx`
   - `src/features/inquiries/__tests__/inquiry-workflow.test.tsx`
4. **Step 4 — Engagement Panel (`src/features/engagement/`), Follow-ups Wiring (`IQF-12`, `IQF-14`, `IQF-15`), Full Gates:**
   - `src/features/engagement/engagement-constants.ts`, `engagement-api.ts`, `useEngagement.ts`, `EngagementPanel.tsx`, `NotesTab.tsx`, `AssignmentsTab.tsx`, `FollowUpsTab.tsx`, `CommunicationsTab.tsx`, `TimelineTab.tsx`
   - `src/features/follow-ups/parent-type-routes.ts` (register `INQUIRY`), `src/features/follow-ups/__tests__/follow-ups-page.test.tsx` (`UNREGISTERED_KIND` + `INQUIRY` link)
   - `src/features/engagement/__tests__/engagement-panel.test.tsx`, `src/test/a11y.test.tsx`
   - Run `api:check`, `typecheck`, `lint`, `prettier --check`, `test`, `build`.

## 3. Acceptance Criteria

- [x] **IQF-1** List loads once (`page=0&size=20`, no other filter) and `/api/v1/inquiries/summary`; tiles show totals.
- [x] **IQF-2** Clicking Active tile or status chip syncs URL (`?category=` / `?status=`) and query; reload restores; unknown `sortBy` or `category` falls back to default and is not sent.
- [x] **IQF-3** Debounced search sends `q`; `%` and `_` sent as typed.
- [x] **IQF-4** Assignee filter hidden and `assigneeId` never sent without `USERS` read; shown and wired with `USERS` read.
- [x] **IQF-5** Create form validates limits client-side, posts on valid input, navigates to detail; Read-only sees no New button.
- [x] **IQF-6** `400 VALIDATION_FAILED`, `INQUIRY_BUSINESS_INVALID`, `INQUIRY_MASTER_ITEM_INVALID` show clear messages and keep typed values.
- [x] **IQF-7** Requester fields and message are read-only plain text; HTML/script text never executes.
- [x] **IQF-8** Edit sends only the three editable fields + `version`; `409 INQUIRY_VERSION_CONFLICT` shows conflict message + Reload button and preserves typed values.
- [x] **IQF-9** Change status lists only active `INQUIRY_STATUS` items with `category === 'ACTIVE'`, posts `statusItemId` + `version`, updates badge.
- [x] **IQF-10** Assign shows only with Write + `USERS` read; updates inquiry to `ASSIGNED`, refetches assignments; handles `409 ENGAGEMENT_ASSIGNEE_ALREADY_ASSIGNED`.
- [x] **IQF-11** Close requires reason (1–500 chars), shows Closed banner, hides all write controls; `409 INQUIRY_CLOSED` refetches and shows banner.
- [x] **IQF-12** Engagement panel (Notes, People, Follow-ups with server-only Overdue, Conversations, cursor Timeline) works; Read-only sees no write controls.
- [x] **IQF-13** No `INQUIRIES` right shows Forbidden and hides menu item; Read-only sees menu item and no write controls.
- [x] **IQF-14** Follow-up of kind `INQUIRY` links to `/inquiries/{id}`; old no-route test uses `UNREGISTERED_KIND` and passes.
- [x] **IQF-15** Keyboard and screen-reader accessibility: tiles, chips, tabs, rows, dialogs, status picker operable; focus returns on dialog close; `aria-live` announces tab/status changes; no status by colour alone; axe-core clean.
