# 10 — Roles and Access Control (per business, per page, read/write)

Added 14-12-2026.

## 1. Requirement

- You sell the product to a **business** (a tenant). When it is sold, the buyer's account is created as the **Admin** user of that business.
- The Admin can **create roles** (for example Manager and User) and, for **every page**, give each role **Read** and/or **Write** access.
- Every business has its own roles and its own settings; one business cannot see or affect another.

## 2. What Market Access does (observed)

The account menu shows the user's role ("Super Administrator") and a **Switch Company** list of seven companies (so one login can belong to several companies). The sidebar contents differ per account. I did not find a role-management screen, so the matrix below is our design, not a copy.

## 3. Model

```mermaid
erDiagram
  TENANT ||--o{ ROLE : "defines"
  ROLE ||--o{ ROLE_PAGE_ACCESS : "grants"
  PAGE ||--o{ ROLE_PAGE_ACCESS : "is granted on"
  TENANT ||--o{ TENANT_MEMBERSHIP : has
  APP_USER ||--o{ TENANT_MEMBERSHIP : joins
  ROLE ||--o{ TENANT_MEMBERSHIP : "assigned to"
```

| Table | Columns |
|---|---|
| `page` (global registry, defined in code and seeded by migration) | `code` (e.g. `LEADS`), `group` (CRM, Support, Master data, Settings), `name`, `description`, `sort_order`, `admin_only` (cannot be granted to non-admin roles) |
| `role` (per tenant) | `tenant_id`, `name`, `description`, `is_system` (true only for ADMIN), `access_version` |
| `role_page_access` | `role_id`, `page_code`, `can_read`, `can_write`; rule `can_write ⇒ can_read` |
| `tenant_membership` | `tenant_id`, `user_id`, **`role_id`** (one role per user per business in the first release), `status` (INVITED, ACTIVE, DISABLED) |

### 3.1 Pages (rows of the matrix)

| Group | Pages |
|---|---|
| CRM | Dashboard, Inquiries, Leads, Deals, Archived deals, Businesses, Contacts |
| Support | Support tickets |
| Messaging | Message templates |
| Master data | Business types, Services, Query types, Lead statuses, Lead sources, Pipelines and stages, Follow-up and communication lists, Contact lists, Ticket lists, Products and services, Geography (one row per master or master group, see doc 09) |
| Settings | Users, Roles and access, API keys and integrations, Sender accounts (email), Notification rules, Audit log, Business settings |

Parked pages (Campaigns, Mail approvals, Planner, Reports) have **no rows**. When a page is built later it registers itself in `page` and appears in every role's matrix with no access by default; Admin automatically has it.

## 4. Rules

| # | Rule |
|---|---|
| 1 | **Admin is created with the business.** Provisioning creates the tenant, seeds masters/pipelines/templates, creates the system role **ADMIN** and an invited user holding it, with the buyer's email. The buyer sets a password from the invitation link. |
| 2 | ADMIN has Read + Write on every page, including pages added in future. Its matrix cannot be edited or deleted. |
| 3 | A business must always keep **at least one active Admin**: demoting, disabling or deleting the last Admin is refused. |
| 4 | Only the system **ADMIN** role can create roles and edit matrices. Pages flagged `admin_only` (Roles and access, Users, API keys) can never be granted to others in the first release. *(Decided 16-12-2026: the earlier wording that let a role with Write on Roles and access edit matrices contradicted this and would let a role grant itself every right.)* |
| 5 | **Write implies Read.** Write covers create, edit, status change, convert, assign, complete and **soft delete** (recoverable by Admin). Permanent deletion and data erasure are Admin-only actions, not matrix cells. |
| 6 | **Read without Write**: the page and its data are visible; every create/edit/delete control is hidden and the API answers 403. |
| 7 | **No Read**: the page is absent from the menu, its URL shows "no access", and the API answers 403. |
| 8 | Roles can be created from a blank matrix or **cloned** from another role. One-click starters **Manager** and **User** are offered at onboarding with sensible defaults; they are ordinary editable roles, not hidden system roles. |
| 9 | A role in use cannot be deleted until its users are moved to another role. |
| 10 | Changing a matrix takes effect **within 15 seconds** (at once on the server that saved it), the same short cache as the session check; the matrix is cached by `role.access_version` and is never stored in tokens. *(Decided 16-12-2026; replaces "next request", which costs an extra query on every request.)* |
| 11 | Every change to roles, matrices, memberships and invitations is written to the audit log. |
| 12 | Users can belong to several businesses with a different role in each; the active business is chosen at login or by "Switch business". |

### 4.1 Cross-page actions

Operations that touch several pages need access on each:

| Action | Requires |
|---|---|
| Convert inquiry to lead | Write on Inquiries **and** Write on Leads |
| Convert lead to deal | Write on Leads **and** Write on Deals |
| Add contact from a lead or deal | Write on Contacts |
| Create lead or deal from a business | Write on Businesses (read) **and** Write on Leads / Deals |
| Send a templated message from any record | Write on that record's page **and** Read on Message templates |
| Follow-ups, communication log, notes, attachments, assignees, timeline on a record | Governed by the **record's page** (Leads, Deals, Inquiries, Support tickets) |
| Create a ticket from a contact or business | Write on Support tickets |
| Add a missing option inline in a form | Write on the relevant master page (otherwise the "add" link is hidden) |

## 5. Enforcement

- **Backend is the source of truth.** A single annotation, for example `@RequiresAccess(page = LEADS, level = WRITE)`, is checked by one method-security component that loads the caller's matrix for the active business. Controllers and services never check role *names*.
- The permission set is cached per `(tenant, role, access_version)`.
- **Frontend mirrors the backend:** `GET /api/v1/me/access` returns `{ role, pages: { LEADS: {read, write}, … } }`; the menu, routes and buttons read from it. The frontend never decides security, it only hides what the API would reject.
- Tenant isolation (doc 03 section 2) is independent of roles and applies first; a role never grants cross-business access.
- Public and system API keys are **not roles**: they carry explicit scopes (doc 05).
- Tests: a table-driven integration test iterates every endpoint × every access level (none, read, write) and asserts 403/200; another asserts last-admin protection and cross-tenant denial.

## 6. Screens

| Screen | Content |
|---|---|
| **Roles** list | Name, description, users count, created; actions: new, clone, edit, delete (if unused) |
| **Role editor** | Name and description; the **matrix**: pages grouped by section, columns Read and Write as switches; group-level "all read / all write"; search; unsaved-changes bar; "view as this role" preview of the menu |
| **Users** list | Name, email, role (dropdown), status, last login; invite, resend, disable, change role; last-admin guard messages |
| **Invitation** | Email with expiring single-use link; the invitee sets a password and enters the business with the assigned role |

## 7. Provisioning a sold business

```mermaid
flowchart LR
  A[You create the business<br/>in the platform console<br/>name, plan, buyer email] --> B[Tenant created<br/>masters, pipelines,<br/>templates seeded]
  B --> C[System role ADMIN created]
  C --> D[Buyer invited as ADMIN]
  D --> E[Buyer sets password<br/>and signs in]
  E --> F[Admin creates Manager and User roles,<br/>sets read/write per page,<br/>invites team]
```

Self-serve sign-up later reuses the same provisioning step. Your own platform console (`/admin/v1`, platform staff only, audited) is separate from tenant roles.

### 7.1 Inviting and managing members (built 16-12-2026, ADR-0013)

| From | Action | To | Rule |
|---|---|---|---|
| (none) | invite | INVITED | Emailed single-use link; counts toward 200 members and 50 invitations per day |
| INVITED | accept (new person sets a password, or an existing account signs in and accepts) | ACTIVE | The Admin never sees the link |
| INVITED | resend | INVITED | Old links stop working; 60 s between resends |
| INVITED | revoke | DISABLED | Open links stop working |
| DISABLED, never accepted | resend | INVITED | Cannot be enabled |
| DISABLED, accepted before | enable | ACTIVE | |
| ACTIVE | disable, or change role | DISABLED, ACTIVE | Refused when it would leave the business without an active Admin (checked in code under a lock, and again by a database trigger) |

An Admin may give the Admin role to others. A member changed or disabled loses access on the next request on this server, and within 15 seconds on another server (cache lifetime). Limits not solved here: an invitee with no active business cannot sign in to accept; there is no password reset; an Admin can create a password-less account for any email address, which blocks provisioning that same address until it is handled by the platform operator.

## 8. Not decided / assumptions

- One role per user per business in release 1; several roles with a union of rights can come later.
- "Own records only" data scope (a user sees only records assigned to them) is a natural next step but was **not requested**; not designed in detail.
- Field-level permissions (for example hiding deal value) are out of scope.
