# Business and Contacts (backend)

Status: built and tested 16-12-2026; frontend not started. Plan: `docs/plans/16-12-2026 - upcraft-crm-platform_business-and-contacts_plan.md`. Decision: `docs/decisions/ADR-0014-business-and-contact.md` (Proposed).

**Glossary.** *Tenant* or *workspace* is the buyer's own company (the sign-in "business"). *Business* here is a CRM organization the workspace sells to. A *contact* is a person at one business.

## Code map (`backend/src/main/java/com/upcraft/crm/`)
| Package | Content |
|---|---|
| `business/controller`, `service`, `service/impl`, `repository`, `entity`, `dto`, `mapper`, `config` | Business endpoints and logic. `BusinessReferenceService` is what other modules may ask; `BusinessDependents` is what the business module asks them. |
| `contact/...` | Contact endpoints and logic; `ContactBusinessDependents` answers the business module's counts; `ContactTrait` is the fixed list of eight. |
| `common/validation` | `@PlainText` (no control characters), `@HttpUrl` (http and https only). |
| `common/util` | `ListQuerySupport` (page size cap, sort allow-list, `like` escaping), `TextCleaner`. |
| `common/dto/PageResponseDTO` | The list envelope (ADR-0010). |
| `db/migration/V7__business_and_contact.sql` | Both tables, Row-Level Security, composite foreign key, checks, grants. |

## Endpoints (`/api/v1`)
Page rights: Businesses endpoints need `BUSINESSES`, Contacts endpoints (including a business's contact list) need `CONTACTS`; Read for GET, Write for everything else.

| Method and path | Notes |
|---|---|
| `GET /businesses` | `q` (name, city, email, code), `active`, `page`, `size` (1 to 100), `sortBy` (name, city, createdAt), `sortDirection` |
| `POST /businesses`, `GET/PATCH/DELETE /businesses/{id}` | `PATCH` takes all editable fields plus `version`; `DELETE` is refused while the business has contacts |
| `POST /businesses/{id}/deactivate`, `/activate` | idempotent |
| `GET /businesses/{id}/summary` | `{ contactCount }` |
| `GET /businesses/{id}/contacts` | up to 200 contacts in name order |
| `GET /contacts` | `q` (name, email, phone), `businessId`, `active`, `emailUnsubscribed`, paging, `sortBy` (fullName, title, createdAt) |
| `POST /contacts`, `GET/PATCH/DELETE /contacts/{id}` | `businessId` is required on create and cannot be changed |

Errors: `VALIDATION_FAILED` (400), `RESOURCE_NOT_FOUND` (404, also for another workspace's id), `BUSINESS_VERSION_CONFLICT`, `CONTACT_VERSION_CONFLICT`, `BUSINESS_HAS_CONTACTS`, `BUSINESS_INACTIVE`, `BUSINESS_LIMIT_REACHED`, `CONTACT_LIMIT_REACHED` (409).

## Settings
`crm.business.max-businesses-per-tenant` (default 5000), `crm.contact.max-contacts-per-tenant` (default 20000).

## Known limits
- Unknown fields in a request body are ignored (global application behaviour), never bound.
- Working hours are plain times without a time zone; phone numbers are stored as typed.
- No business type, owner, custom fields, duplicate detection, import or export yet.
- Search uses `ILIKE`; add a trigram index when measurements ask for it.
- The search text `q` travels in the URL query string, so it can hold a name, email or phone. Responses are `no-store` and this application writes no access log, but the proxy or load balancer in front must not log query strings of `/api/v1/contacts` and `/api/v1/businesses`.
- Database errors are logged by exception class and SQLState only (the database's text holds the row's values, which are personal data); Hibernate's own SQL error log is off. The detail is in the database's own log, found by trace id.
- Adding a contact holds a shared lock on its business, and deleting a business holds an exclusive one; creates take a per-workspace advisory lock at the limit check. Both last until the transaction ends.
- Contact answers carry the business name, and the business summary carries the contact count, so a role with only one of the two pages sees that much of the other.
- `emailUnsubscribed` is stored and editable but nothing enforces it yet; the bulk-mail step must.
- Tests ran against a local PostgreSQL, not Docker; run `mvn test` once with Docker.
