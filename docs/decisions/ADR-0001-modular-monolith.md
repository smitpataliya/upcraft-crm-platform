# ADR-0001 — Modular monolith on Spring Boot

- Status: Accepted by the owner, 14-12-2026. Refined by ADR-0015 (17-12-2026): how the public `api` of a module is declared and checked.
- Date: 2026-12-14

## Context
New multi-tenant CRM to be sold as SaaS. Small team, no customers yet, needs transactional integrity across lead/deal conversion, must stay evolvable for years.

## Options
1. Modular monolith with enforced module boundaries (Spring Modulith, ArchUnit).
2. Microservices.
3. Unstructured layered monolith.

## Decision
Option 1. One deployable, one database, modules communicate only through their public `api` package and domain events.

## Consequences
+ One deploy, simple local dev, real transactions.
+ A module can be extracted later because its boundary is already an interface plus events.
− Discipline is needed; mitigated by module tests that fail the build on boundary violations.
− Scaling is per application instance, not per module (acceptable for the foreseeable load).

Would change if: one module (for example bulk email) needs independent scaling or a different release cadence.
