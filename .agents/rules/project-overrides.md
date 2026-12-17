---
trigger: always_on
description: "Project-specific rule overrides and invariants for upcraft-crm-platform (ADRs 0004, 0009, 0010, 0012, 0013)."
---

# Upcraft CRM Platform — Project Overrides

These project-level rules supplement and override the workspace defaults when working in `upcraft-crm-platform`:

1. **Password Hashing (`ADR-0009`)**: Use Argon2id via Spring Security `DelegatingPasswordEncoder` (BCrypt accepted for verification). Overrides `security-logging.md` item 4.
2. **API Response & Error Shape (`ADR-0010`)**: Success responses return plain DTOs (lists use `PageResponseDTO`); errors return RFC 9457 `application/problem+json` with `code` (`ErrorCode`), `traceId`, and field `errors`. Overrides `ApiResponseDTO` in `api-design.md` and `spring-layers.md` item 4.
3. **Database Roles & RLS (`ADR-0002`, `ADR-0008`)**: Schema changes go strictly through Flyway migrations (`app_migrator`). Runtime queries run as `app_runtime` (non-owner) with Hibernate `@TenantId` and PostgreSQL `FORCE ROW LEVEL SECURITY`.
4. **Frontend Session & API Contract (`ADR-0004`, frontend shell plan)**:
   - Keep `frontend/` same-origin with `/api` proxied to the backend (`credentials: 'same-origin'`); never add cross-origin backend URLs.
   - Store access tokens and `/accept-invitation` / `/join` fragment tokens in memory only (never `localStorage`, `sessionStorage`, IndexedDB, query keys, logs, or URLs after `history.replaceState`).
   - All API types come from `frontend/openapi/openapi.json` via `openapi-typescript`; `src/lib/problem.ts` is the sole hand-written contract exception because the OpenAPI snapshot omits error responses.
   - Never modify `backend/` during frontend-only tasks, and never touch `upcraft-agency-os` or `Upcraft-tech`.
