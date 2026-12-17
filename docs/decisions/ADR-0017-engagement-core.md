# ADR-0017: Engagement core, parent resolver, authorization and timeline

- **Status:** Accepted (17-12-2026, owner approved the Inquiry slice plan).
- **Date:** 17-12-2026
- **Deciders:** Owner, Architect
- **Refines:** ADR-0003 (one engagement engine with `parent_type` + `parent_id`). It does not replace it.

## Context
ADR-0003 chose a polymorphic parent reference. It did not say how the engine finds out whether a parent exists without depending on the parent's module, how a request is authorized when the page depends on the parent type, how the timeline is paged, or which parts ship first. The Inquiry slice is the first parent. Lead, Deal and Ticket arrive later and must reuse the same code.

## Decision Drivers
- No module cycle: `inquiry` needs `engagement`, so `engagement` cannot import `inquiry` (ADR-0015).
- Page-level access (ADR-0006, ADR-0012) must hold for every engagement endpoint; a follow-up on a lead needs the Leads page, not an Inquiries page.
- Cross-tenant and cross-parent leaks (an id from parent A used under parent B) must be impossible.
- The first slice must stay small.

## Options Considered
1. **Flat endpoints (`PATCH /follow-ups/{id}`) as in doc 05.** Rejected: the parent type is not in the path, so the page to check is only known after loading the row, and a static `@RequiresAccess` cannot express it.
2. **(Selected) Endpoints nested under the parent** (`/inquiries/{id}/follow-ups/{followUpId}/complete`), one thin controller per parent type, all delegating to one `EngagementService`. Each controller method carries its own static `@RequiresAccess(page of that parent)`. The service checks that the follow-up belongs to that parent.
3. **One generic controller `/{parent}/{id}/...` with a dynamic check.** Rejected for now: it needs a programmatic access check on every method and hides the access rule from the start-up guard.

## Decision
1. **Parent lookup by inversion:** `engagement` defines `EngagementParentLookup` (exists in this tenant, parent type, page code to guard, open or closed). A parent module registers one bean per parent type; `engagement` collects them by injection. `EngagementParentResolver` is the only code that validates a parent on write, inside the tenant.
2. **Tables (all tenant data, Row-Level Security, composite foreign keys where a target is in the same module):** `history_event` (append-only), `note`, `follow_up` and `follow_up_contact`, `communication_log` and `communication_log_contact`, `assignment`. Contacts are checked through a `ContactReferenceService` (new, `contact::api`), like Business does today.
3. **History:** `HistoryRecorder.record(...)` is called by the service in the same transaction as the change (not through a listener), so a change and its history cannot separate. `history_event` is insert-only (`app_runtime` has `INSERT, SELECT` only).
4. **Timeline:** keyset paging on `(occurred_at, id)` with an opaque cursor, a type filter, and a hard page-size cap. Own events only in this slice; ancestor events (inquiry to lead to deal) come with the Lead plan.
5. **Follow-up status is a fixed code enum** (`SCHEDULED, COMPLETED, RESCHEDULED, CANCELLED`), not a master list (assumption A2, differs from doc 09 row 12). Overdue is computed, never stored. Modes, communication types and outcomes are master items (ADR-0016).
6. **My queue:** `GET /api/v1/follow-ups?bucket=overdue|today|upcoming&assigneeId=` returns only follow-ups whose parent type the caller can read; the list of readable parent types comes from `CallerAccess`.
7. **Not in this slice:** attachments (needs an object-storage decision), reminders by email, the `message` compose flow, and ancestor timeline.
8. **Integrity:** on write, the resolver rejects a missing parent or one that is soft-deleted or in another tenant (it cannot see it). A read-only integrity query that reports orphans exists as a test helper now; the scheduled job is later work.

9. **Contact names in engagement responses (owner decision 17-12-2026: accept):** follow-up and communication responses include the names of the linked contacts, and they are shown to any role that may read the parent's page, even a role without Read on the Contacts page. The names are not hidden or re-checked per response. The contact must still belong to the same business and tenant (composite foreign key, `EngagementContactReferenceTest`). Only the name is returned; no email, phone or other contact field.

## Consequences
- **Positive:** one implementation for every parent; the start-up access guard still sees a static annotation on every endpoint; no module cycle; no extra permission check or lookup on each follow-up and communication response.
- **Negative / trade-offs:** doc 05's flat follow-up paths change (doc 05 is updated with this plan); one thin controller per parent type, so adding Lead means one more small class and a lookup bean. No database foreign key to the parent (ADR-0003). A role with access to a parent but not to Contacts can read the names of the contacts linked to that parent's follow-ups and communications (decision 9).
- **Would change if:** orphans appear in practice (then per-parent foreign keys, same API); or a role that can read a parent but must not learn contact names is introduced (then hide the names for roles without Contacts read, which adds a check per response).

## Follow-up & Verification
`EngagementParentResolverTest`, `EngagementIsolationTest` (tenant and parent), `EngagementAccessTest` (Read-only role cannot write, no-Read role gets 403), `TimelinePagingTest`, `HistoryAppendOnlyTest`, `ModularityTest`.
