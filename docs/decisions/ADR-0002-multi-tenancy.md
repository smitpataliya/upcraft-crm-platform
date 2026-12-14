# ADR-0002 — Shared schema multi-tenancy with `tenant_id` and Row-Level Security

- Status: Accepted by the owner, 14-12-2026 (hard to reverse). PostgreSQL over MySQL is part of this decision. The Phase 0 spike must confirm Hibernate `@TenantId` + RLS under a non-owner role on Spring Boot 4; if it fails, fall back to Spring Boot 3.5 (the tenancy design itself stays).
- Date: 2026-12-14

## Context
Customers' data must never mix. We expect many small tenants and a few large ones. Retrofitting tenancy into a schema later is very costly (agency-os has none).

## Options
| Option | Isolation | Operations | Notes |
|---|---|---|---|
| Database per tenant | Strongest | Migrations, pools and backups multiplied by tenant count | Good for enterprise tenants |
| Schema per tenant | Strong | Migrations multiplied; catalog and pool pressure | Worst of both at scale |
| **Shared schema + `tenant_id` + RLS** | Strong if two layers are used | Single migration path | Chosen |

## Decision
Shared schema. Layer 1: Hibernate `@TenantId` on all tenant entities. Layer 2: PostgreSQL RLS with `FORCE ROW LEVEL SECURITY`, policy on `app.tenant_id` set with `set_config(..., true)` per transaction. App connects as a non-owner role; migrations run as a separate owner role. Missing tenant setting returns zero rows.

## Consequences
+ One schema, one migration, cheap tenants.
+ A forgotten filter or native query cannot leak data.
− Every table needs `tenant_id` and an RLS policy; tests must cover isolation.
− A noisy tenant can affect others; mitigated by indexes, quotas and the option to move a tenant to a dedicated database (tenant → datasource routing kept behind one interface).
− Platform-admin and background jobs need explicit tenant handling.

Would change if: a customer contractually requires a dedicated database (then use the routing interface for that tenant only).
