# Upcraft CRM Platform — Documentation

Working title and folder name; both are placeholders. Written 14-12-2026. Status 16-12-2026: design approved (see the status line below); the backend foundation (tenancy, login, provisioning, access matrix, users and invitations) and the frontend shell (sign in, Users, Roles and access) are built. The CRM modules are not.

## What this is

A new, multi-tenant, sellable CRM and customer-engagement platform, replacing the idea of redesigning `upcraft-agency-os`. Backend: Java + Spring Boot. Frontend: React. The product pattern is taken from Market Access: **Business → Contacts → Inquiry / Lead → Deal**, with follow-ups, communication logs, emails and a history timeline on every record, plus a message-template library and an external API so upcraft.tech can push inquiries in.

## Reading order

| # | Document | Read it for |
|---|---|---|
| 01 | [Reference analysis](01-reference-analysis.md) | What Market Access does, what agency-os has, gaps to fix |
| 02 | [Product requirements](02-product-requirements.md) | Modules, features with priority, non-functional targets |
| 03 | [Architecture](03-architecture.md) | Multi-tenancy, modules, engagement engine, inquiry flow, security, stack |
| 04 | [Data model](04-data-model.md) | Tables, conventions, Row-Level Security pattern |
| 05 | [API design](05-api-design.md) | REST conventions, endpoint catalogue, public inquiry API |
| 06 | [Frontend stack](06-frontend-stack.md) | shadcn/ui vs Ant Design vs MUI vs Mantine, and the full choice |
| 07 | [Roadmap, risks, open questions](07-roadmap-risks-open-questions.md) | Phases, risks, the 10 open questions |
| 08 | [Support page and ticketing](08-support-and-ticketing.md) | upcraft.tech Support page → ticket in this platform |
| 09 | [Master data](09-master-data.md) | The 22 reference lists and their admin pages |
| 10 | [Roles and access](10-roles-and-access.md) | Admin at purchase, roles, Read/Write per page |
| — | [Decisions (ADRs)](decisions/) | Hard-to-reverse decisions with options and consequences (ADR-0001 to ADR-0018; ADR-0016 to ADR-0018 are Accepted 17-12-2026, see the Inquiry slice plan) |
| — | [Plans](plans/) | Implementation plans, the Phase 0 spike report and review reports |
| — | [Modules](modules/) | What is built, per module: [Frontend shell](modules/frontend-shell.md) |
| — | [Handoffs](handoffs/) | Where things stand and what the owner must do next: [Frontend shell, 16-12-2026](handoffs/16-12-2026%20-%20upcraft-crm-platform_frontend-shell_handoff.md) |

**Parked (owner, 14-12-2026):** Campaigns, Mail approvals, Planner, Reports. Not designed, not built. **Bulk Mail is in scope** (simple bulk send, owner decision 14-12-2026); its design is still to be written.

**Status 14-12-2026:** ADR-0001 to ADR-0007 accepted by the owner. Open: how `Upcraft-tech` is deployed, Bulk Mail design, Phase 0 plan approval.

## Decisions in one screen

| Topic | Proposal |
|---|---|
| Backend | Java 21, Spring Boot 4.0.x (3.5 fallback), **modular monolith** (Spring Modulith) |
| Database | **PostgreSQL**, Flyway migrations, UUIDv7 ids |
| Multi-tenancy | Shared schema, `tenant_id` + Hibernate `@TenantId` + **PostgreSQL Row-Level Security** |
| Inquiry / lead / deal | **One engagement engine** (`parent_type` + `parent_id`) so all three have identical follow-ups, logs, messages, notes, files, assignees, timeline |
| History | Append-only `history_event` (timeline) + `message` table (exact rendered text, template version, status) + separate `audit_log` |
| Templates | Versioned, channel + sequence number + variables, safe logic-less rendering, preview |
| Website → platform | `POST /public/v1/inquiries` with scoped API key; saved first, **email sent afterwards via outbox** from the tenant's sender account |
| Frontend | **React + Vite SPA, shadcn/ui + Tailwind, TanStack Router/Query/Table**, generated API client (runner-up: Ant Design) |
| Support | Support page on upcraft.tech → `POST /public/v1/tickets` → **ticket** (`TCK-…`) in Upcraft's tenant, confirmation + team emails via outbox |
| Master data | 22 reference lists as per-business data; generic `master_item` + structured products/pipelines/geography; one admin screen pattern |
| Access | Buyer is created as **Admin**; Admin creates roles (Manager, User…) and sets **Read/Write per page per role**; backend enforces, UI mirrors |

## Not done / not verified

- Documents 01 to 10 are design documents written before the build; where a built module differs, the module page and the plan say so. **The Support page is not live and no ticket exists yet**; nothing in upcraft.tech or any other project was changed. The frontend smoke test passed once against the real backend (16-12-2026, Claude's local set-up); the owner's run on the Docker database is still to do.
- Market Access backend behaviour is inferred from the UI only; the Dashboard, Reports, Support Tickets, Archived Deals and campaign wizard were not opened.
- Version numbers (Spring Boot, PostgreSQL, libraries) must be re-checked when the project is scaffolded.
- Project folder scaffolding required by the workspace rules (`AGENTS.md`, `.agents/`, etc.) has not been created yet; run the `project-setup` skill once you approve this plan.
