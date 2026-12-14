# 09 — Master Data (Master Pages)

Added 14-12-2026. Requirement: "Check the master pages. Handle all the data from the master table."

## 0. Interpretation, please confirm

I could not find a page or menu called "master" in Market Access. The only `/master/` URL is Support Tickets, and the URLs `/market/master`, `/market/master/roles`, `/market/master/users` and `/market/settings` return 404 for the Super Administrator account. So this document treats **master data = every reference list that drives dropdowns, statuses, workflow and catalogue in the product**, collected from what I observed in Market Access and agency-os, and gives each its own admin page. If you meant a specific page or database table, tell me which and I will align this document to it.

## 1. Principles

1. **Nothing hard-coded.** Every dropdown list below is data, per tenant, seeded on tenant creation and editable by users with Write access to that master page.
2. **Workflow-driving lists keep a fixed category.** The tenant may rename, recolour, reorder and add statuses, but each maps to a built-in category (for example `OPEN / ACTIVE / PAUSED / DONE / CLOSED`) because code logic and dashboards use the category, not the label.
3. **No hard delete when referenced.** Referenced items can only be **deactivated** (hidden from new entries, kept on old records). Unreferenced custom items can be deleted. System items cannot be deleted.
4. **Everything is audited** (who changed what, before/after).
5. **Tenant-owned** and covered by Row-Level Security, except the global geography reference tables.

## 2. Two storage shapes

| Shape | Used for | Tables |
|---|---|---|
| **Simple masters**: code, label, colour, order, optional parent and a few attributes | Most lists | `master_type` (definition, global) and `master_item` (tenant data) |
| **Structured masters**: items with their own fields | Products/services, pipelines and stages, geography, sender accounts | Dedicated tables |

`master_type`: `code`, `name`, `category_required` (does each item need a workflow category), `categories[]`, `supports_parent`, `supports_color`, `attribute_schema jsonb` (extra fields such as `defaultAssignee`, `probability`), `is_system`.
`master_item`: `tenant_id`, `type_code`, `code`, `label`, `category`, `color`, `sort_order`, `parent_id`, `attributes jsonb`, `is_system`, `is_active`, plus the usual audit columns. Unique on `(tenant_id, type_code, code)`.

## 3. The master catalogue

| # | Master (page) | Source | Shape | Seeded defaults | Workflow category? |
|---|---|---|---|---|---|
| 1 | Business types | MA "Healthcare/ORG type" (Diagnostics, Radiology, Neurology, Hospital, Others); agency-os "industry" | simple | Generic set; tenant replaces with its own | no |
| 2 | Business services | MA "Services" multi-select | simple | empty | no |
| 3 | Countries, states, cities | MA country/state/city | **structured, global** (ISO data, not tenant-owned; tenant can add a missing city) | ISO 3166 + India states/cities | no |
| 4 | Inquiry query types | MA ("Report / PDF Output", "Software / Technical Issue", "User Registration") | simple | General, Pricing, Technical, Partnership, Other | no |
| 5 | Inquiry statuses | MA New, Assigned, In Progress, Converted, Closed | simple | those five | **yes** (OPEN, ACTIVE, CONVERTED, CLOSED) |
| 6 | Lead statuses | MA New, In Progress, Cancelled; agency-os 19 statuses with categories | simple | New, In Progress, Cancelled, plus the agency-os outreach set as optional | **yes** |
| 7 | Lead sources | agency-os | simple | Website, Referral, Cold outreach, Event, Social | no |
| 8 | Interest levels | agency-os hot/warm/cold | simple | Hot, Warm, Cold, Not interested, Unknown | **yes** (ranking) |
| 9 | Pipelines and deal stages | MA Discussion, Presentation/Demo, Proposal & Quotation, Negotiation, Closed Won, Closed Lost | **structured** (probability, kind OPEN/WON/LOST) | those six, one default pipeline | **yes** (kind) |
| 10 | Lost / cancel reasons | agency-os, MA cancel | simple | Price, Timing, Competitor, No response, Other | no |
| 11 | Follow-up modes | MA Call, Meeting, Email, Video Call, WhatsApp, SMS, Visit | simple | those seven | channel mapping (EMAIL, WHATSAPP, SMS, CALL, MEETING, VISIT) |
| 12 | Follow-up statuses | MA (5 statuses; Scheduled seen) | simple | Scheduled, Completed, Rescheduled, Cancelled | **yes** |
| 13 | Communication types | MA Call, Email, Face to Face, Teams Call, Conference Meeting | simple | those five | channel mapping |
| 14 | Communication outcomes | MA 9 outcomes (Connected, No Response, Callback Requested, Follow-up Required, Interested, Not Interested, Need More Information, Demo Requested, Proposal Requested) | simple | those nine | `positive / neutral / negative` |
| 15 | Contact traits | MA 8 personality traits | simple | those eight | no |
| 16 | Contact roles / designations | MA "Role" free text | simple (suggest list, free text still allowed) | empty | no |
| 17 | Ticket categories | MA General, Technical, Product Issue, Billing | simple, attribute `defaultAssignee` | those four | no |
| 18 | Ticket priorities | MA Low, Medium, High, Critical | simple, attributes `slaResponseMinutes`, `slaResolutionMinutes` | those four | **yes** (rank) |
| 19 | Ticket statuses | MA Open, Assigned, In Progress, Waiting Customer, Resolved, Closed | simple | those six (doc 08) | **yes** |
| 20 | Products / services | MA Product/Service catalogue (grouped by therapeutic area); used by deals and tickets | **structured** (name, code, group, description, price, currency, active) | empty | no |
| 21 | Message template categories | agency-os `first_contact`, follow-ups | simple | First contact, Follow-up, Offer, Thank-you, Support | no |
| 22 | Attachment types | — | simple | Proposal, Contract, Quotation, Other | no |

Parked masters (their pages are parked): campaign statuses, mail approval states, planner task statuses, report definitions. They are **not created** now.

Roles are access configuration, not master data; see doc 10.

## 4. Master pages (UI)

One screen pattern for all simple masters, so adding a list costs a registration, not a new page:

```
Settings > Master data
 ├─ left: searchable list of master types (grouped: Business, Sales, Engagement, Support, Catalogue, Geography)
 └─ right: table of items
      columns: label · code · category · colour · order · used by (count) · active
      actions: add, edit, drag to reorder, deactivate / reactivate, delete (only if unused and not system),
               import CSV, export CSV
      guards: system items locked (label/colour editable, key and category not),
              deactivating shows "used by 38 records, they keep this value"
```

Structured masters (products, pipelines, geography) get their own purpose-built pages with the same look. Every master type is **one row in the role matrix** (doc 10), so an admin can give a manager Write on "Lead statuses" and only Read on "Pipelines".

## 5. API

| Endpoint | Purpose |
|---|---|
| `GET /master-types` | Catalogue of master types the caller may read (drives the left list) |
| `GET /masters/{typeCode}/items?active=` | Items for a dropdown or the admin table |
| `POST /masters/{typeCode}/items`, `PATCH …/{id}`, `POST …/{id}/deactivate`, `POST …/reorder`, `DELETE …/{id}` | Maintenance (Write on that master) |
| `POST /masters/{typeCode}/import`, `GET …/export` | CSV |
| `GET /masters/bundle?types=…` | Several lists in one call for form screens (cached; ETag) |
| `/products`, `/pipelines`, `/geo/countries`, `/geo/states`, `/geo/cities` | Structured masters |

Public API exposes only an allow-listed read-only subset (for example product list on the support form).

## 6. Behaviour that must hold

- Dropdowns show **active** items only; existing records still display deactivated labels.
- Renaming an item changes the display everywhere immediately; history events keep the code and a label snapshot.
- Validation: any foreign reference to a master item must belong to the same tenant and type (checked in the service and by composite foreign keys where possible).
- New tenant provisioning runs the **seed** for every master with `is_system = true` items (Flyway migration for global data; a `TenantSeeder` for per-tenant data).
- Cache per tenant with invalidation on write; master reads are the hottest queries in the product.

## 7. Open points

Which of the 22 lists should be editable by tenants versus fixed in the first release? Default: all editable except the workflow categories themselves.
