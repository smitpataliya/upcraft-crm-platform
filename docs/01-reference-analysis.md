# 01 — Reference Analysis

What was studied, what was found, and what it means for the new product.

- **Reference app:** Market Access (`qa1.topiapi.com/market`), a QA environment, read-only walkthrough on 14-12-2026. Nothing was created, edited or sent. Forms were opened and closed without saving.
- **Existing app:** `upcraft-agency-os` (read from source: migrations, routes, docs).
- **Not verified:** the Market Access Dashboard, Reports, Support Tickets, Archived Deals and the Campaign creation wizard were not opened. Server-side behaviour (APIs, database, permissions) is not visible from the browser, so anything about the backend below is an inference and is marked as such.

---

## 1. Market Access — how it is organised

### 1.1 Navigation

Dashboard · Inquiries · Prospects (leads) · Deals · Archived Deals · Healthcares (Organization) · Product/Service · Bulk Mail · Campaign · Mails Approvals · Planner · Support Tickets · Reports.

The bulk-mail page says "across your tenant", so Market Access is itself multi-tenant.

### 1.2 The data hierarchy (this is the pattern you asked to copy)

```
Organization (Healthcare)          <- created first, holds the business info
   ├── Contacts                    <- people at the organization
   ├── Prospects (leads)           <- "Process to Prospect" button on the organization card
   │      └── Deal                 <- "Convert To Deal" button on the prospect
   └── Deals                       <- "Create Deal" button also exists directly on the organization
Inquiry (website contact-us)       <- converts into a lead ("convert website inquiries into active sales leads")
```

An organization card shows live counts: `1 Contact · No Prospects · 2 Deals`. 468 organizations, 33 prospects and 47 deals in the QA data.

### 1.3 Organization (Healthcare/Organization) fields

Name, Type (Diagnostics, Radiology, Neurology, Hospital, Others…), Country, State/Province, City, Services, Address, Email, Primary phone, Secondary phone, Website, Organization code, Client ID (ERP). Filters: search, country, state, more filters.

### 1.4 Contact fields (added from inside a prospect or deal, saved against the organization)

Name*, Role*, Email, Phone, LinkedIn, Responsibility*, Remarks, Working hours (start/end), Active/Inactive, "Unsubscribe (Emails)" flag, Organization*, and eight **personality traits** checkboxes (Analytical, Decisive, Relationship-focused, Innovative, Detail-oriented, Results-driven, Collaborative, Risk-taker).

### 1.5 Prospect (lead) detail page

Header: title, status badge (New / In Progress / Cancelled), organization, created/updated by and date, description, and the buttons **Add Contact · Edit · Cancel Prospect · Convert To Deal**.
Tabs: **Overview** and **Timeline**. Inside Overview, four sub-tabs, each with a count badge:

| Sub-tab | What it holds |
|---|---|
| **Follow Up** | Scheduled future actions. Table: Subject, Scheduled date/time (red "Overdue" label), Description, Contact persons, Status (filterable), Outcome, Actions (Complete, ⋮ menu). |
| **Communication Log** | Record of things that already happened. Grid or Card view, search, refresh, view/edit/delete. |
| **Email** | Sent-email list plus **Compose Email** (To, CC, BCC, Subject, rich-text body, attachments). |
| **Responsible Person** | Active assignees and **Assignment History**. |

### 1.6 Follow-up form

Subject (max 200)*, Date & time*, **Follow-up mode** (Call, Meeting, Email, Video Call, WhatsApp, SMS, Visit)*, Contact persons*, Description (max 5000)*.

### 1.7 Communication-log form ("Log Communication")

| Field | Values / limits |
|---|---|
| Communication type* | Call, Email, Face to Face, Teams Call, Conference Meeting |
| Contact persons* | multi-select from the organization's contacts |
| Subject*, Call start time*, Duration (minutes)*, Agenda* (2000) | |
| **Outcome*** | Connected, No Response, Callback Requested, Follow-up Required, Interested, Not Interested, Need More Information, Demo Requested, Proposal Requested |
| Comments | 3000 |

Table columns: Subject, Type, Date & time, Outcome, Agenda, Comment, Contacts, Logged by, Actions.

### 1.8 Timeline = "History Tracker"

A vertical event feed with filter chips (Follow Up, Call, Email) showing a count each, plus Clear All and Reload. Real example from one prospect (newest first):

1. *Call Log Added* — "Added call log 'Follow up' at 15 Sep 2026 06:30 (Connected)"
2. *Follow-up Completed* — "Completed follow-up 'Follow up' with outcome: Connected"
3. *Follow-up Created* — "Created follow-up 'Follow up' scheduled for 16 Sep 2026 08:30 via EMAIL"

Each entry shows the actor and date. Inference: completing a follow-up with an outcome also produced a communication-log row (same subject, outcome Connected). That is a good behaviour to copy.

### 1.9 Deal detail page

Same shell as a prospect, plus a **stage bar**: Discussion → Presentation/Demo → Proposal & Quotation → Negotiation → Closed Won → Closed Lost. Buttons: Add Contact, Edit, Cancel Deal, **Export Report**. Sub-tabs: Follow Up, **Product/Service**, **Attachments**, **Schedule Meeting**, Communications Log, Email, **Notes**, Responsible Person. Deals can be archived (separate "Archived Deals" page).

### 1.10 Inquiries

"Manage and convert website contact-us inquiries into active sales leads." KPI tiles (All 22, New 14, Assigned 3, In Progress 0, Converted 1, Closed 1), filters (status multi-select, query type, date range, search), Cards/Table toggle, **Add New Inquiry**. Each inquiry has a number (`INQ-000135`), organization, query type (for example "Report / PDF Output", "Software / Technical Issue"), message, requester name, date, assignee and email.
I could not find an inquiry detail page (clicking a card did not navigate), and no follow-up, communication-log or history UI was visible for inquiries.

### 1.11 Bulk mail, campaigns, approvals

Campaign list with sender account, recipient count and sent count, status (DRAFT, WAITING_FOR_APPROVAL, COMPLETED, FAILED), created time, and actions View / Report / Duplicate / Cancel. KPI tiles: total campaigns, pending approvals, emails sent, delivery success, open rate, click rate. An **Unsubscribed Emails** tab, and a separate approval page ("review and approve email campaigns before sending").

### 1.12 Other

Planner (calendar/list, internal and external tasks, status colours), Product/Service catalogue (therapeutic area), cards-or-table toggle on every list page.

### 1.13 Inferences about how it is built

- UI looks like **Ant Design** (its icon names, tag-style multi-select with "+ 2 …", "Page Size" selector, table sorters).
- Identifiers look like **UUIDv7** (`01a23aac-b2e8-7818-…`), which sort by creation time.
- Single-page app; list filters appear to be server-side (counts such as "Showing 12 of 468").

---

## 2. Gaps in Market Access worth fixing (our opportunity)

| # | Gap observed | Our answer |
|---|---|---|
| G1 | Email compose has **no template picker** | Template library usable from every compose and follow-up screen |
| G2 | Inquiries have **no** follow-ups / communication log / history | Inquiry, Lead and Deal share one engagement engine |
| G3 | Email, call and follow-up are three separate stores; no single "what did we send" view | One **message history** table with rendered snapshot, template version and delivery status |
| G4 | Healthcare vocabulary is baked in (Healthcare, Therapeutic area) | All vocabularies are tenant-configurable lookups; the product says "Business" |
| G5 | Inquiry sources look manual | Public API with API key, so websites push inquiries in directly |

---

## 3. Current `upcraft-agency-os` — what to keep and what to leave behind

### 3.1 Keep (domain knowledge, not code)

- Outreach model: channels (WhatsApp, Instagram DM, phone, email), **4-stage message sequences**, interest level (hot / warm / cold / not interested), follow-up queue buckets (overdue / today / upcoming) with snooze (+1d, +3d, +7d).
- Seed templates and the `{{owner_name}} {{business_name}} {{city}} {{industry}}` variable idea.
- Configurable lead statuses and deal stages with colour and probability.
- Audit log table and soft delete.
- Denormalised summary columns on the lead for fast list filtering (last contacted, next follow-up).

### 3.2 Leave behind

| Problem in current app | Why it blocks a sellable product |
|---|---|
| **No tenant concept** anywhere in the schema | Cannot host two customers safely. Retrofitting `tenant_id` later touches every table, query and index. |
| Raw `mysql2` SQL strings in route files; business logic in routes | No layering, hard to test, easy to leak data across tenants |
| Migrations that swallow errors (`try { ALTER … } catch {}`) | Silent schema drift between environments |
| Template route guesses the stage from the template *name* (`includes('2nd')`…) | Fragile; stage must be a real column |
| `follow_ups` is lead-or-deal only; inquiries do not exist | Cannot give every entity the same engagement features |
| Single global `lead_statuses` / `deal_stages` | Every customer needs its own vocabulary |
| Express + secrets in `.env` | No per-tenant secrets, no encryption at rest for sender accounts |

### 3.3 Conclusion

A new project is the right call. Reuse the product knowledge, not the code.

---

## 4. Update 14-12-2026 — parked pages and extra findings

**Parked by the owner, skipped from now on:** Campaigns (1.11), Mails Approvals (1.11), Planner (1.12) and Reports. Sections 1.11 and 1.12 stay in this file only as a record of what was seen before the instruction; no design or work follows from them. (Update 14-12-2026: the owner confirmed Bulk Mail is **not** parked; it is in scope as a simple bulk send, see doc 07 question 9. The Market Access Bulk Mail page itself was not inspected in detail.) I did not open the Reports page at all.

**Support Tickets (`/market/master/customer-tickets`)** — detail in `08-support-and-ticketing.md`. Numbering `TCK-00147`; 6 statuses; priorities Low/Medium/High/Critical changeable inline; categories General/Technical/Product Issue/Billing; create form with product, client identity search, phone, subject, description, attachments; 140 of 146 tickets were created by an external error monitor, so tickets are also created through an API.

**Account menu:** shows the user's role ("Super Administrator"), a **Switch Company** list (7 companies, each its own tenant with logo and email) and Settings (theme, language, view preferences, user). No role-management or master-data screen was reachable from there or from the sidebar. Direct URLs `/market/master`, `/market/master/roles`, `/market/master/users` and `/market/settings` return 404.

**Master data in practice:** the app is full of reference lists (business type, services, country/state/city, query types, follow-up modes, communication types and outcomes, personality traits, ticket categories and priorities, deal stages, products). All were collected in `09-master-data.md`. The management screens for them were not found, so the master pages are our design.

**Role-based access:** only the role label and company switcher were visible. The per-page read/write matrix in `10-roles-and-access.md` is our design.
