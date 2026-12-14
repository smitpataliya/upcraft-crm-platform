# ADR-0006 — Page-level Read/Write access per role, with Admin created at purchase

- Status: Accepted by the owner, 14-12-2026 (hard to reverse). Editable starter roles (Manager, User) are offered to the Admin on request.
- Date: 2026-12-14

## Context
Each sold business must manage its own staff. The owner's rules: the buyer is created as Admin; the Admin creates roles such as Manager and User; Read and Write are set per page, per role.

## Options
1. Fixed roles (Admin, Manager, User) with hard-coded rights.
2. Fine-grained permission codes (`lead:create`, `lead:delete`, …) grouped into roles.
3. **Page registry + per-role Read/Write matrix** (two switches per page), Admin implicit full access.

## Decision
Option 3. `page` registry in code, `role` per tenant, `role_page_access(role, page, can_read, can_write)`, write implies read, one role per user per business in release 1, enforcement by one method-security annotation on the backend, mirrored in the UI from `GET /me/access`. Admin role is system-managed, immutable, always has every page (including future ones), and a business always keeps at least one active Admin. No matrix in JWT; cache keyed by `role.access_version`.

## Consequences
+ Matches exactly how the owner described it; easy for an Admin to understand; a new page costs one registry row.
+ Adding pages later (the parked ones) does not touch existing roles.
− Coarser than permission codes: "can edit but not delete" is not expressible. Soft delete under Write is recoverable by Admin; permanent deletion is Admin-only. If customers demand finer control, add optional action-level overrides on top of the same table.
− Cross-page actions need rules (doc 10 section 4.1).

Would change if: buyers ask for separate Delete/Export rights or record-level scopes ("own records only").
