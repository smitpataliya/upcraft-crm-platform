# 08 — Support Page and Ticketing

Added 14-12-2026. Requirement: users of upcraft.tech can raise a support request on a **Support page**; every request becomes a **ticket in this platform**.

## 1. What Market Access does (observed)

Page "Support Tickets" (URL prefix `/market/master/`), described as "Manage product support tickets, track resolutions, and respond to query communications".

| Aspect | Observed |
|---|---|
| Number | `TCK-00147`, sequential |
| Status tiles | All 146, Open 140, Assigned 1, In Progress 1, Waiting Customer 0, Resolved 4, Closed 0 |
| Filters | search by number/subject, status multi-select, priority, product, clear, refresh |
| Columns | Ticket #, Subject (+ "Category: Technical"), Product, Priority (coloured, **change inline**), Status, Assigned to, Created by (name + email), Created at, Actions |
| Create form | Product*, Client/User identity (search within that product's users; auto-fills name and email), Phone (optional), Category* (General, Technical, Product Issue, Billing), Priority* (Low, Medium, High, Critical; default Medium), Subject*, Description* (5000), Attachments (optional) |
| Automation | 140 of 146 tickets are created by an external monitor ("Sonokyn Error Monitor") with subject "Automated System Generated". So **tickets can also be created by other systems through an API**, and there is no de-duplication (many near-identical open tickets). |
| Not verified | The ticket detail page (clicking the number did not navigate), the conversation/response UI, SLA handling. |

## 2. Design

### 2.1 Scope

| Item | Decision |
|---|---|
| Public support page | A new `/support` page in the **upcraft.tech website project** (a separate React project), calling this platform's public API. |
| Ticket handling | New `ticket` module inside this platform, with the **same engagement engine** as inquiry/lead/deal (`parent_type = TICKET`): follow-ups, replies, internal notes, attachments, assignees, timeline. |
| Every tenant | Any tenant can use the ticket module for its own customers and can create its own API key for its own website. upcraft.tech simply uses **Upcraft's own tenant**. |
| Out of scope for now | Customer self-service portal with login, SLA reporting (reports page is parked), live chat. |

### 2.2 Flow

```mermaid
sequenceDiagram
  participant V as Visitor on upcraft.tech/support
  participant P as Public API /public/v1/tickets
  participant DB as PostgreSQL
  participant O as Outbox worker
  participant M as Email (sender account)
  V->>P: POST ticket + X-Api-Key (scope tickets:create) + Idempotency-Key + CAPTCHA token
  P->>P: key -> tenant, origin check, rate limit, validate, link contact by email
  P->>DB: ONE transaction: ticket(OPEN, TCK-00148) + history_event + outbox(TicketCreated)
  P-->>V: 201 {number: "TCK-00148"}
  O->>M: confirmation email to requester (ticket number)
  O->>M: notification email to the support team
  O->>DB: log both as messages on the ticket
```

### 2.3 Support page (upcraft.tech)

Fields: Name*, Email*, Phone, **Product / service** (dropdown, loaded from `GET /public/v1/support/options`), Category* (General, Technical, Product Issue, Billing), **How urgent is this?** (Low / Medium / High; the visitor *suggests* urgency, staff set the real priority, "Critical" is staff-only), Subject*, Description*, Attachments (up to 3 files, 5 MB each; PDF, PNG, JPG, TXT), consent checkbox, CAPTCHA (Turnstile) and a hidden honeypot field.
After submit: a success panel showing the ticket number and "we emailed you a confirmation".
Errors never reveal internal details; double-click is harmless thanks to the idempotency key.

The page is part of the upcraft.tech project, not of the CRM frontend. It uses a **publishable key** limited to `tickets:create` and `support:options:read`, with an origin allow-list (same model as the inquiry form).

### 2.4 Ticket model

Fields: number (`TCK-` + per-tenant sequence), requester name/email/phone (snapshot), optional `contact_id` / `business_id` (matched by email), product, category, priority, status, subject, description, source (`WEBSITE_API`, `MANUAL`, `SYSTEM`), `fingerprint` (for de-duplication of automated tickets), assigned-to, first-response-at, resolved-at, closed-at, `source_meta` (page URL, user agent, IP hash).

Statuses are master data with a fixed **category**, because behaviour depends on the category, not the label:

| Default status | Category | Meaning |
|---|---|---|
| Open | OPEN | New, untouched |
| Assigned | ACTIVE | Has an owner |
| In Progress | ACTIVE | Being worked |
| Waiting Customer | PAUSED | SLA clock paused |
| Resolved | DONE | Fix delivered; auto-close after N days without reply |
| Closed | CLOSED | Final |

Tenant admins may rename, recolour, reorder and add statuses; each must map to a category.

### 2.5 Behaviour rules

- **Duplicate control:** same `fingerprint` (hash of source + normalised subject + product) within a window attaches an occurrence counter to the existing open ticket instead of creating a new one. Manual and website tickets use email + subject + 10 minutes.
- **Replies:** staff reply is a `message` (email) on the ticket; the customer's email reply is captured when inbound email is added (later). Internal comments are `note` rows never shown to the customer.
- **Assignment:** by hand, or by a default assignee per category (master data), recorded in assignment history.
- **Priority change** is inline in the list (as in Market Access) and creates a history event.
- **Link to CRM:** if the requester's email matches a contact, the ticket shows the business and contact and appears in the business's activity; otherwise it stays unlinked and offers "Create contact".
- **Notifications:** `TicketCreated` → requester confirmation (template `ticket_received`) and team notification, both rules editable by admins; `TicketStatusChanged` → optional email to requester.
- **SLA (later):** per priority first-response and resolution targets; clock pauses in PAUSED status.

### 2.6 API

Public: `GET /public/v1/support/options`, `POST /public/v1/tickets` (body below), `POST /public/v1/tickets/{id}/attachments` (multipart, only while the ticket was created by the same idempotency key within 15 minutes) — or attachments inline in the create call as multipart.

```json
{
  "name": "A. Customer",
  "email": "customer@example.com",
  "phone": "+91 90000 00000",
  "productCode": "WEB_HOSTING",
  "category": "TECHNICAL",
  "urgency": "HIGH",
  "subject": "Site is down since morning",
  "description": "…",
  "source": { "pageUrl": "https://upcraft.tech/support" },
  "consent": true
}
```

Response `201`: `{ "id": "…", "number": "TCK-00148", "status": "OPEN" }`. Errors, idempotency and rate limits as in doc 05 section 4. System integrations (like the monitor seen in Market Access) use a separate key with scope `tickets:create:system`, may set `priority`, `source=SYSTEM` and `fingerprint`.

Internal (`/api/v1`): `GET/POST /tickets`, `GET/PATCH /tickets/{id}`, `POST /tickets/{id}/status`, `POST /tickets/{id}/priority`, `POST /tickets/{id}/assign`, `GET /tickets/summary` (status tiles), plus the shared engagement endpoints with `{parent} = tickets`.

### 2.7 Screens (CRM frontend)

Ticket list (status tiles, filters, priority inline change, cards/table) and ticket detail (header with number/status/priority, requester card with linked business and contact, conversation = messages + notes, attachments, assignees, timeline). Access is controlled by the page row **Support tickets** in the role matrix (doc 10).

### 2.8 Done means (acceptance)

1. A visitor submits the form on `upcraft.tech/support` and receives a ticket number on screen and by email.
2. The ticket exists in Upcraft's tenant with the right product, category, requester and source `WEBSITE_API`, and a history event.
3. The team notification email is sent; if email is down, the ticket still exists and the email retries.
4. Replaying the same submission does not create a second ticket; a burst of requests from one origin is rate-limited.
5. A user without access to the Support tickets page cannot read or change tickets through the UI or the API.

### 2.9 What it takes to make it live

Not built yet. Required in order: platform foundations (tenancy, auth, roles) → ticket module and public API → upcraft.tech `/support` page → Upcraft tenant configured with sender account, API key and notification rule (credentials via environment/secret store, never in chat or git) → deployment of platform and website. See the roadmap.
