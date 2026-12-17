# Upcraft CRM Platform — Architecture Overview

This file is the project architecture entry point required by workspace `AGENTS.md`. For the full approved system design and ADRs, start with [03-architecture.md](03-architecture.md) and [decisions/](decisions/).

---

## 1. System Structure

```
Browser (Vite SPA: frontend/)
   │  same-origin /api/v1/* (HttpOnly SameSite=Strict refresh cookie;
   │  Bearer access token in memory only)
   ▼
Spring Boot 4.0.10 Modular Monolith (backend/, com.upcraft.crm)
   ├── platform       tenant resolution, provisioning, system bootstrap
   ├── iam            login, JWT access + rotating refresh cookie, roles, page-access matrix, invitations
   ├── business       CRM customer/prospect organizations (businesses) and summary counts
   ├── contact        CRM contacts per business, traits, working hours
   ├── audit          append-only audit log
   ├── notification   invitation & transactional email delivery (SMTP, off by default)
   └── common         shared DTOs, ErrorCode, RFC 9457 ProblemDetail handler, pagination
   │
   ▼  Flyway migrations (app_migrator) / runtime queries (app_runtime + PostgreSQL RLS)
PostgreSQL 16 (shared schema, tenant_id + @TenantId + FORCE ROW LEVEL SECURITY)
```

---

## 2. Key Architectural Decisions

- **Modular monolith (`ADR-0001`)**: One Spring Boot deployable; module boundaries enforced by `ModularityTest` with Spring Modulith 2.2.0 (rule in `ADR-0015`); ArchUnit layer rules are not added yet.
- **Shared-schema multi-tenancy (`ADR-0002`, `ADR-0008`)**: Hibernate `@TenantId` paired with PostgreSQL Row-Level Security (`FORCE ROW LEVEL SECURITY`) using `set_config(..., true)` per transaction; runtime DB role (`app_runtime`) does not own tables.
- **Frontend stack (`ADR-0004`, `06-frontend-stack.md`)**: Vite SPA with React 19, TypeScript (strict), Tailwind CSS v4, shadcn/ui (Radix), TanStack Router/Query/Table, React Hook Form + Zod, i18next, and an OpenAPI-generated client (`openapi-typescript` + `openapi-fetch`) from `frontend/openapi/openapi.json`.
- **Auth & API contract (`ADR-0009`, `ADR-0010`, `ADR-0011`, `ADR-0012`, `ADR-0013`)**:
  - Argon2id password hashing via `DelegatingPasswordEncoder`.
  - Success responses return plain DTOs (lists use `PageResponseDTO`); errors return RFC 9457 `application/problem+json` with `code` (`ErrorCode`), `traceId`, and `errors`.
  - Refresh tokens rotate in an `HttpOnly`, `SameSite=Strict` cookie (`/api/v1/auth`); the SPA keeps access tokens and invitation tokens in memory only and coordinates cross-tab refresh with Web Locks + `BroadcastChannel`.
  - Fail-closed page access matrix (`@RequiresAccess`) enforced on the backend (`GET /api/v1/me/access`, `GET /api/v1/pages`) and mirrored in the SPA navigation/guards.

---

## 3. Built vs. Planned

- **Built in `backend/`**: `platform`, `iam`, `business`, `contact`, `audit`, `notification`, `common` (tenancy core, login, provisioning, roles & page-access matrix, users & invitations, CRM businesses & contacts, OpenAPI snapshot test `OpenApiDocumentTest`).
- **Built in `frontend/`**: shell, auth/session, access guards, Users, Roles and access, Businesses (`/businesses`, `/businesses/$businessId`), and Contacts (`/contacts`) verified via Vitest (`33` files, `197` tests) and MSW against `frontend/openapi/openapi.json`; `e2e/smoke.spec.ts` covers IAM + Business/Contacts.
- **Verified**: Docker `mvn test` on 17-12-2026, 199 tests, 0 failures. `ADR-0014` is accepted (17-12-2026). Module boundaries are checked by `ModularityTest` (`ADR-0015`).
- **Pending owner verification**: live Playwright `npm run smoke` against a real backend, and `C-D1` workspace wording confirmation.
- **Planned (not yet built)**: CRM modules (`inquiry`, `lead`, `deal`, `ticket`, shared `engagement` engine, `master`, `template`, `messaging`, `integration`).
