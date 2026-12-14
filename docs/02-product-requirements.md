# 02 — Product Requirements

Working title: **Upcraft CRM Platform** (final product name to be decided).
Positioning: a multi-tenant CRM and customer-engagement platform for service businesses and agencies, sold as SaaS. First customer: Upcraft Tech itself.

## 1. Users

| Persona | Needs |
|---|---|
| Sales / account executive | Work my queue of follow-ups, log every conversation, send templated messages fast, see the full story of a lead |
| Sales manager | See pipeline, overdue follow-ups, who owns what, dashboard counts |
| Tenant admin | Configure statuses, templates, roles, sender email, API keys for the website |
| Platform owner (you) | Create and suspend tenants, plans, usage, support access with audit |
| Website visitor (indirect) | Submits an inquiry; gets an optional confirmation |

## 2. Core flow

```
Business (+ info) → Contacts → Inquiry / Lead → Deal → Won / Lost
                          └── every step: follow-ups, communication logs, messages, notes, files, history
```

1. A **business** is created first, with its info.
2. **Contacts** are added to the business (from the business page or from inside a lead/deal).
3. An **inquiry** arrives (website API or manual). It can be assigned, worked, and **converted to a lead**.
4. A **lead** is worked through outreach and **converted to a deal**. A lead can also be started directly from a business ("Process to Prospect").
5. A **deal** moves along a pipeline to Won or Lost, and can be archived.
6. On inquiry, lead and deal alike: follow-ups, communication logs, emails/messages, notes, attachments, responsible persons, and a **history timeline**.

## 3. Functional requirements

Priority: **M** = must (MVP), **S** = should (v1), **C** = could (later).

### 3.1 Tenant, users, access
| ID | Requirement | P |
|---|---|---|
| T1 | Admin-created tenants (self-serve later); each business's data is fully isolated. **The buyer's account is always created as that business's Admin** (doc 10) | M |
| T2 | Users invited by email; one user can belong to several tenants | M |
| T3 | **Role-based access per business:** the Admin creates roles (for example Manager, User) and sets **Read and/or Write per page, per role**; Write implies Read; changes apply on the next request | M |
| T3a | Admin role is system-managed: full access to every page (including future ones), cannot be edited or deleted, a business always keeps at least one active Admin | M |
| T3b | User management: invite by email, assign role, change role, disable, resend invitation | M |
| T3c | Every role, matrix and membership change is audited | M |
| T3d | "See only my records" data scope | C (not requested; later) |
| T4 | API keys with scopes, expiry, revocation | M |
| T5 | MFA (TOTP) | S |
| T6 | SSO (OIDC/SAML) | C |
| T7 | Plans, seat/usage limits, billing | S |
| T8 | White-label branding and sub-domain per tenant | S |

### 3.2 Business, contact
| ID | Requirement | P |
|---|---|---|
| B1 | CRUD business with type, address, phones, website, code, external id; search and filters; cards/table view | M |
| B2 | Business card shows counts of contacts, leads, deals and has "Create lead" and "Create deal" actions | M |
| B3 | CRUD contact under a business with role, responsibility, working hours, active flag, email-unsubscribed flag, traits | M |
| B4 | Duplicate detection (same name+city, same email/phone) with merge | S |
| B5 | CSV/Excel import and export | S |
| B6 | Custom fields per tenant | S |

### 3.3 Inquiry
| ID | Requirement | P |
|---|---|---|
| I1 | Public API to create inquiries (section 4 of the API doc) | M |
| I2 | Inquiry list with status KPI tiles, filters, cards/table; status NEW → ASSIGNED → IN_PROGRESS → CONVERTED / CLOSED | M |
| I3 | Inquiry **detail page** with the full engagement panel (follow-ups, communication log, emails, notes, attachments, responsible persons, history) | M |
| I4 | Convert to lead in one click, carrying contact info, assignment and history | M |
| I5 | Email notification to configured recipients on every new inquiry; optional auto-reply to the visitor | M |
| I6 | Spam controls: honeypot, CAPTCHA, rate limit, duplicate detection | M |

### 3.4 Lead
| ID | Requirement | P |
|---|---|---|
| L1 | Lead list: search, status chips, responsible-person filter, interest level, "never contacted", "overdue follow-up", cards/table | M |
| L2 | Lead detail: header actions (Add contact, Edit, Cancel, Convert to deal), Overview and Timeline tabs, engagement panel | M |
| L3 | Tenant-configurable statuses with colours; interest level (hot/warm/cold) | M |
| L4 | Outreach sequence view: which of messages 1–4 per channel has been sent | S |
| L5 | Bulk actions: assign, change status, send template | S |

### 3.5 Deal
| ID | Requirement | P |
|---|---|---|
| D1 | Pipeline with configurable stages, probability, Kanban and table views | M |
| D2 | Deal detail with stage bar, engagement panel, products/services, attachments, meetings | M |
| D3 | Won/Lost with reason; archive; export report (PDF) | M |
| D4 | Multiple pipelines per tenant; weighted forecast | S |

### 3.6 Engagement (shared)
| ID | Requirement | P |
|---|---|---|
| E1 | **Follow-up**: subject, date/time, mode, contacts, description; complete with outcome (and schedule next); reschedule/snooze; cancel; overdue highlighting; reminders | M |
| E2 | **Communication log**: type, direction, contacts, subject, start time, duration, agenda, outcome, comment; grid and card view; edit/delete | M |
| E3 | **Email**: compose (To/CC/BCC/subject/rich body/attachments) with **template picker**; send through the tenant's sender account; delivery status | M |
| E4 | **Manual channels** (WhatsApp, Instagram DM, SMS, call): render a template, open/copy, mark as sent, logged as a message | M |
| E5 | **Responsible persons**: active assignees plus assignment history | M |
| E6 | **Notes** and **attachments** | M |
| E7 | **Timeline** with filter chips and counts, covering own events and ancestors' events after conversion | M |
| E8 | "My follow-ups" queue: overdue / today / upcoming, snooze +1d/+3d/+7d | M |
| E9 | ~~Planner calendar~~ **Parked** (owner decision 14-12-2026) | — |
| E10 | Inbound email capture into the timeline (Gmail/IMAP) | C |
| E11 | WhatsApp through a provider (optional per tenant) | C |

### 3.7 Message templates (new page)
| ID | Requirement | P |
|---|---|---|
| M1 | Template library: create, edit, clone, deactivate; filter by channel and category | M |
| M2 | Fields: name, channel, category, **sequence number (1st–4th message)**, subject, body, language | M |
| M3 | Variable chips (business, contact, lead, deal, user, tenant) with live preview using a real record | M |
| M4 | Immutable versions; messages record the version used | M |
| M5 | System templates seeded per tenant (agency outreach set from agency-os); tenant can clone | M |
| M6 | Template usage stats (sent, replied) | C |

### 3.8 History and audit
| ID | Requirement | P |
|---|---|---|
| H1 | Everything added to an inquiry/lead/deal (follow-ups, logs, messages, status, assignment, conversion) appears in the timeline with actor and time | M |
| H2 | **Message history** shows the exact rendered text, template and version, channel, delivery status | M |
| H3 | Admin audit log with field-level before/after | S |

### 3.9 Reporting
| ID | Requirement | P |
|---|---|---|
| R1 | Dashboard: inquiries by status, leads by status, pipeline value by stage, follow-ups due, conversion rates | M |
| R2 | ~~Reports page and exports~~ **Parked** (owner decision 14-12-2026) | — |

### 3.10 Support tickets (added 14-12-2026; details in doc 08)
| ID | Requirement | P |
|---|---|---|
| S1 | **Support page on upcraft.tech** where a visitor submits name, email, phone, product, category, urgency, subject, description, attachments | M |
| S2 | Each submission is created as a **ticket in this platform** (`TCK-` number), returned to the visitor and emailed to them | M |
| S3 | Ticket list with status tiles, filters (status, priority, product), inline priority change; ticket detail with replies, internal notes, attachments, assignees, timeline | M |
| S4 | Statuses, priorities, categories are master data (workflow category fixed) | M |
| S5 | Duplicate control for automated tickets; system API key for monitors | S |
| S6 | Team notification and requester confirmation emails through notification rules | M |
| S7 | SLA targets by priority with pause on waiting-customer | C |

### 3.11 Master data (added 14-12-2026; details in doc 09)
| ID | Requirement | P |
|---|---|---|
| MD1 | Every dropdown/status list in the product is master data, per business, seeded at creation (22 masters catalogued) | M |
| MD2 | One generic admin page for simple masters (add, edit, reorder, deactivate, import/export CSV), purpose-built pages for products, pipelines and geography | M |
| MD3 | Referenced items can only be deactivated; system items cannot be deleted; workflow lists keep a fixed category | M |
| MD4 | Each master type is a separate row in the role-access matrix | M |

### 3.12 Parked (owner decision 14-12-2026, "ignore for now, skip")
**Campaigns, Mail approvals, Planner and Reports** pages (and the bulk-email campaign list that belongs with campaigns). No design, build or test effort is spent on them; they have no access-matrix rows. They stay parked until the owner re-opens them.

### 3.13 Out of scope for the first release (candidates for later modules)

Invoicing, projects and task delivery from agency-os, ERP sync, mobile app, customer self-service portal.

## 4. Non-functional requirements

| Area | Target (to be confirmed) |
|---|---|
| Isolation | Zero cross-tenant reads, proven by automated tests on every endpoint |
| Availability | 99.5% to start, with documented backups and restore (RPO ≤ 15 min, RTO ≤ 4 h) |
| Performance | List and detail API p95 < 300 ms at 1 M rows per tenant; inquiry intake p95 < 500 ms; timeline first page < 300 ms |
| Scalability | Stateless app instances behind a load balancer; vertical first, horizontal ready |
| Security | OWASP ASVS L2 as the checklist; secrets encrypted; dependency scanning |
| Privacy | Export and erase per tenant and per contact; consent recorded on inquiries |
| Usability | Desktop-first, responsive; keyboard friendly; WCAG 2.1 AA for core flows |
| Maintainability | Module boundaries enforced by tests; OpenAPI contract in CI; test pyramid with Testcontainers |
| Observability | Logs, metrics, traces with tenant and request ids; alerts on failed email jobs |
