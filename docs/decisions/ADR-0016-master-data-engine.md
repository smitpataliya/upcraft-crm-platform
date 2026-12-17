# ADR-0016: Master data engine (simple lists), how it is stored, seeded, referenced and guarded

- **Status:** Accepted (17-12-2026, owner approved the Inquiry slice plan and M1).
- **Date:** 17-12-2026
- **Deciders:** Owner, Architect
- **Refines:** ADR-0007 (generic `master_type` / `master_item` for simple lists). It does not replace it.

## Context
ADR-0007 chose a generic table for simple lists and dedicated tables for structured masters. It left open how items are seeded for existing and new businesses, how a foreign key to a master item is kept to the right list and the same business, how "used by" counts work, which access page guards which list, and what "delete" means when the application role cannot delete rows. The Inquiry slice is the first consumer: inquiry statuses, inquiry query types, follow-up modes, communication types and communication outcomes.

## Decision Drivers
- Cross-tenant leakage is the product-ending risk (R1): every new tenant table needs Row-Level Security and tests.
- `app_runtime` has no `DELETE` right (V7). Nothing is hard-deleted; the codebase uses `status = 9` with `deleted_at`.
- Workflow code must depend on a fixed **category**, never on a label a tenant can rename.
- A new simple list must cost a registration and a seed, not a new page or table.

## Options Considered
1. **Plain foreign key to `master_item(id)`; list type and tenant checked only in the service.** Rejected: one missed check lets an inquiry point at another list's item or another business's item.
2. **One lookup table per list.** Rejected in ADR-0007 (22 tables and 22 screens).
3. **(Selected) `master_item` with a composite foreign key `(master_item_id, tenant_id, type_code)`.** The referencing table carries a stored generated column holding the constant type code, so the database itself refuses a wrong list or a wrong business. The service still checks, for clear error messages.

## Decision
1. `master_type` is global (no `tenant_id`), written only by Flyway, `SELECT`-only for `app_runtime`. It holds `code`, `name`, `category_required`, `categories[]`, `supports_color`, `attribute_schema jsonb`, `is_system`, and the access page that guards it.
2. `master_item` is tenant data with `FORCE ROW LEVEL SECURITY`, unique on `(tenant_id, type_code, code)` and on `(id, tenant_id, type_code)` (the target of composite foreign keys). `category` is required when the type says so and must be one of the type's categories. System items cannot change `code` or `category` and cannot be deleted; label, colour and order stay editable.
3. **Delete** is a soft delete (`status = 9`), allowed only for a non-system item that nothing references. A referenced item can only be **deactivated** (`is_active = false`): hidden from new entries, still shown on old records.
4. **"Used by" count:** each consumer module registers a bean implementing `MasterUsageCounter` (type code, tenant, item id returns a count). `master` discovers them through injection of the list, so `master` never depends on its consumers.
5. **Seeding:** `MasterSeeder.seedTenant(tenantId)` inserts the missing system items for every registered type and never overwrites an edit. It runs (a) when `iam` publishes a `BusinessProvisionedEvent` (handled inside the provisioning transaction) and (b) once at start-up for every existing business that lacks them. This direction keeps `master` depending on `iam`, never the other way round (no module cycle).
6. **Access:** a list maps to one existing page code. Reads of items are open to any signed-in member of the business (labels only, already isolated by Row-Level Security) so dropdowns work on every screen; writes need Write on the mapped page, checked by a `MasterAccessChecker` that uses the caller's `CallerAccess`. In this slice: `INQUIRY_QUERY_TYPE` to `QUERY_TYPES`; `INQUIRY_STATUS` to `QUERY_TYPES` (assumption A1, no `INQUIRY_STATUSES` page exists in the registry); `FOLLOW_UP_MODE`, `COMMUNICATION_TYPE`, `COMMUNICATION_OUTCOME` to `FOLLOW_UP_LISTS`.
7. **No cache in this slice.** Reads are one indexed query per list. A cache (it would need Caffeine, a new dependency) is added only when a measurement asks for it.
8. Every create, change, deactivate, reorder and delete is written to the audit log.

## Consequences
- **Positive:** the database enforces "right list, right business" (verified by a migration test, see plan acceptance MD-4). New simple lists are a Flyway row plus a seed definition. Workflow code uses categories.
- **Negative / trade-offs:** a stored generated column on each referencing table; `attributes jsonb` stays unchecked by the database (the service validates declared keys). Foreign keys on generated columns are assumed to work on PostgreSQL 16 and are **not yet verified**; if the migration test fails, fall back to a `CHECK` through a trigger or to service-only validation plus a nightly integrity query, and record that here.
- **Open:** CSV import and export, `GET /masters/bundle` ETag caching, and the structured masters (products, pipelines, geography) are later work.

## Follow-up & Verification
`MasterItemIsolationTest`, `MasterSeedTest`, `MasterReferenceIntegrityTest` (wrong list and wrong business refused by the database), `MasterDeactivateDeleteTest`, `RlsCatalogGuardTest` (new tables listed), `ModularityTest`.
