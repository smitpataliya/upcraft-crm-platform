# ADR-0007 — Master data: generic `master_item` plus structured masters

- Status: Accepted by the owner, 14-12-2026 (all 22 reference lists confirmed as the meaning of "master table")
- Date: 2026-12-14

## Context
Every list in the product (statuses, types, outcomes, categories, modes, traits) must be data per business, and each needs an admin page. 22 lists were catalogued (doc 09). Some drive workflow, some carry extra fields (products, stages with probability, geography).

## Options
1. One table per master (22+ tables, 22+ pages).
2. One generic table for everything, including products and pipelines.
3. **Generic `master_type` / `master_item` for simple lists; dedicated tables for structured masters (products, pipelines/stages, geography).**

## Decision
Option 3. Workflow-driving lists carry a fixed **category** that code uses, so tenants can rename and add items without breaking logic. Referenced items are deactivated, never hard-deleted. Each master type is a row in the access matrix (ADR-0006).

## Consequences
+ A new simple list costs a registration and a seed, no new page or table.
+ Dropdown reads are uniform and cacheable.
− `attributes jsonb` is flexible but unchecked by the database; validated in the service from `master_type.attribute_schema`.
− Foreign keys to master items cannot be enforced as "same type" by a plain FK; enforced in the service and by composite keys where practical.

Would change if: a simple master grows structure of its own (then promote it to a dedicated table).
