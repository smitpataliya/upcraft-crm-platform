# Upcraft CRM Platform

A multi-tenant CRM and customer-engagement product that Upcraft sells to buyers, each buyer being a separate business (tenant). Pattern taken from the Market Access reference app: Business → Contacts → Inquiry / Lead / Deal, with follow-ups, communication logs and a history timeline on every record. upcraft.tech inquiries and support requests flow into it. `upcraft-crm-platform` is a placeholder name. It replaces the idea of redesigning `upcraft-agency-os`, which must not be changed.

Status (15-12-2026): design approved (ADR-0001 to ADR-0010 accepted by the owner). The Phase 0 spike passed on Spring Boot 4.0.10 (`docs/plans/14-12-2026 - upcraft-crm-platform_phase0-spike-report.md`). The foundation build is in progress: `backend/` holds the tenancy core, the login (IAM) step (security-reviewed, `docs/plans/15-12-2026 - upcraft-crm-platform_iam-login_plan.md`) and the provisioning step (create a business and its Admin by command, accept an invitation; security-reviewed and committed, `docs/plans/15-12-2026 - upcraft-crm-platform_iam-provisioning_plan.md`, ADR-0011) and the page-access matrix step (roles, per-page read/write, `@RequiresAccess` enforcement, fail-closed start-up check, append-only audit log; built and tested 16-12-2026, security-reviewed and committed (`af4f90d`, `ad94d10`), `docs/plans/16-12-2026 - upcraft-crm-platform_iam-access-matrix_plan.md`, ADR-0012); and the Users and invitations step (invite by email, change role, disable and enable, resend and revoke, sign-in-and-accept for existing accounts, last-admin guard in code and in a database trigger; built and tested 16-12-2026, committed (`ad1aa19`), `docs/plans/16-12-2026 - upcraft-crm-platform_iam-users-invitations_plan.md`, ADR-0013; invitation email is off until SMTP settings are put in the git-ignored `.env`); the frontend shell (`frontend/`: sign in, choose business, accept and join invitation, access-aware menu, Users screen, Roles and access screen; built, reviewed and fixed 16-12-2026, 157 tests, `docs/plans/16-12-2026 - upcraft-crm-platform_frontend-shell_plan.md`, handoff `docs/handoffs/16-12-2026 - upcraft-crm-platform_frontend-shell_handoff.md`) is on branch `feat/development`; its smoke test passed 6 of 6 against the real backend on 16-12-2026 (run by Claude on a local PostgreSQL, not the Docker set-up), the owner's own run is still to do; the provisioning command ended by itself only after the context was closed: found and fixed 16-12-2026 (see section 3); Business and Contacts (`backend/` tables `business` and `contact`, `/api/v1/businesses` and `/api/v1/contacts`, plus `frontend/` Businesses and Contacts screens, `/businesses`, `/businesses/$businessId`, `/contacts`, and tests BC-16 to BC-20) are built and verified locally on 16-12-2026 (`docs/plans/16-12-2026 - upcraft-crm-platform_business-and-contacts_plan.md`, `docs/modules/business-and-contacts.md`, ADR-0014 Accepted 17-12-2026; backend suite 199 tests, 0 failures on Docker 17-12-2026; module boundaries checked by `ModularityTest`, ADR-0015; owner browser/smoke pass still to do); the other CRM modules are not built. The design is in `docs/`; start with `docs/README.md`. The active plan is `docs/plans/14-12-2026 - upcraft-crm-platform_phase0-foundations_plan.md`.

---

## 1. Project Overview

- **Name**: Upcraft CRM Platform (placeholder)
- **Artifact / Package**: `backend/` (base package `com.upcraft.crm`) and `frontend/` (Vite SPA), both in this one repository
- **Domain**: multi-tenant sales and support CRM sold as SaaS
- **Role**: Backend API (`backend/`) plus Frontend UI (`frontend/`)

---

## 2. Technology Stack (approved in the ADRs)

- **Runtime**: Java 21 (backend), Node LTS (frontend)
- **Framework**: Spring Boot 4.0.10 as a modular monolith (Spring Modulith 2.2.0 proven in the spike)
- **Database**: PostgreSQL 16, UUIDv7 ids
- **Migrations**: Flyway (migrations run as a separate owner role `app_migrator`; the app runs as `app_runtime`)
- **DB profile**: none yet (the local Docker database has not been started; `db-schema-reader` profile to be added with it)
- **Multi-tenancy**: shared schema, Hibernate `@TenantId` plus Row-Level Security (`FORCE ROW LEVEL SECURITY`); the runtime role must not own tables; tenant set per transaction with `set_config(..., true)` (ADR-0002, ADR-0008)
- **Frontend**: Vite SPA, React, shadcn/ui, Tailwind, TanStack Router/Query/Table, React Hook Form + Zod, API client generated from OpenAPI (runner-up: Ant Design)
- **Key design points**: one engagement engine for inquiry, lead, deal and ticket (`parent_type` + `parent_id`); transactional outbox for emails; public API with scoped publishable API keys; page-level Read/Write roles; 22 master lists

---

## 3. Build, Run & Test Commands

Run in `backend/`. `mvn compile` and `mvn test` were run on 16-12-2026 (192 tests passed, against a local PostgreSQL 16 because the cloud session has no Docker; a run with Docker on the owner's machine is still to do).

- **Compile**: `mvn compile` (Maven wrapper not generated yet; downloading it needs approval)
- **Run tests**: `mvn test` (needs Docker Desktop running; starts a throwaway PostgreSQL 16 container, no `CRM_JWT_SECRET` needed)
- **Run the app**: needs `CRM_JWT_SECRET` (at least 32 random characters) and the database variables in the git-ignored `.env`; not yet run outside tests
- **Create a business and its Admin**: start the backend with `--spring.profiles.active=provision --crm.provision.business-name="..." --crm.provision.buyer-full-name="..." --crm.provision.buyer-email=...` and `CRM_INVITATION_ACCEPT_URL` set; it prints the invitation link once and ends by itself: exit code 0 on success, non-zero on a refusal (run from the packaged jar on 16-12-2026; `ProvisioningCommandProcessTest` starts it as a separate JVM through `main`). Cause of the earlier hang: Spring Modulith Moments (pulled in by `spring-modulith-starter-core`) registers cron tasks, so Spring started a non-daemon scheduler thread (`pool-2-thread-1`). The `provision` profile now excludes `MomentsAutoConfiguration`, and `CrmPlatformApplication.main` ends the JVM with `SpringApplication.exit` after a `provision` run, so a future stray thread cannot hold it open. `CRM_INVITATION_ACCEPT_URL` must be https (http only for localhost). For a lost or expired link use `--crm.provision.reinvite-business=<slug>` instead of the business details. Run it from an interactive terminal only
- **Invitation email**: off by default (`CRM_MAIL_ENABLED=false`): invitations are created and the answer says `invitationEmailSent: false`. To send, the owner puts `CRM_MAIL_ENABLED=true`, `CRM_MAIL_FROM`, `SPRING_MAIL_HOST/PORT/USERNAME/PASSWORD` and `CRM_INVITATION_JOIN_URL` in the git-ignored `.env`; the agent never asks for or reads the SMTP password. Sending is tested with a recording sender only, never against a real mail server
- **Database**: `docker compose up -d` from the repository root needs the owner's approval each time and has not been run; the init script `docker/postgres/init/01-roles-and-database.sh` is unverified
- **Default port**: not yet defined
- **API docs**: not yet defined (OpenAPI is generated by the backend; the frontend uses the committed snapshot `frontend/openapi/openapi.json` written by the backend test `OpenApiDocumentTest`)
- **Frontend** (run in `frontend/`, Node LTS 22+): `npm ci`, `npm run dev` (http://localhost:5173, proxies `/api` to localhost:8080), and the gates that must pass before a commit: `npm run typecheck`, `npm run lint`, `npm run format:check`, `npm run api:check`, `npm test`, `npm run build`. The same six run in CI (`.github/workflows/frontend.yml`, Node 22, on pull requests and pushes to `main` and `feat/development` that touch `frontend/`; no secrets, no backend). `npm run smoke` is the owner-run Playwright test against the real backend (set `SMOKE_ADMIN_EMAIL` and `SMOKE_ADMIN_PASSWORD` in the shell; never in a file). Details: `frontend/README.md`, module map: `docs/modules/frontend-shell.md`

---

## 4. Package / Folder Structure

- `docs/` — approved design (docs 01-10), `decisions/` (ADR-0001 to ADR-0014), `plans/`, `handoffs/`, `modules/`, `completed task/`
- `backend/` — Maven project, base package `com.upcraft.crm`, `application.properties` reads database settings from environment variables
- `docker-compose.yml`, `docker/postgres/init/`, `.env.example` — local PostgreSQL (127.0.0.1:5433), secrets only from a git-ignored `.env`
- `spike/`, `spike-libraries/` — throwaway Phase 0 spike code; not the production backend
- `frontend/` — Vite SPA (`src/app`, `src/features/{auth,access,users,roles,dashboard}`, `src/components/{ui,kit}`, `src/lib`, `src/locales/en.json`, `e2e/`); see `docs/modules/frontend-shell.md`

---

## 5. Key Modules / Features

In scope (see `docs/02-product-requirements.md`):

1. Business (organization), Contacts, Inquiry, Lead, Deal, Ticket on one engagement engine (follow-ups, communication logs, notes, files, assignees, history timeline)
2. Message-template page (versioned templates, variables, preview)
3. Public inquiry API: upcraft.tech inquiries land here; notification email to `smitsoni004@gmail.com` from `upcraft.tech@gmail.com` through the outbox
4. Support page on upcraft.tech creating tickets here (design only until the owner approves the Support page work)
5. Master pages for 22 reference lists (assumption confirmed 14-12-2026)
6. Roles and access: the buyer is created as Admin; only the Admin creates Manager and User roles (editable starter roles are offered); Read/Write per page per role
7. Bulk Mail (in scope since 14-12-2026): simple bulk send of a template to picked contacts or a saved filter, through the outbox, with per-recipient status, unsubscribe link and a daily send limit; no approval step. Not yet designed in the docs.

Parked, do not design or build: Campaigns, Mail approvals, Planner, Reports.

---

## 6. Development Conventions

- Constructor injection only. No field `@Autowired`.
- All schema changes through Flyway migration files. Never alter the database by hand. The agent only reads the database.
- No entities returned from API endpoints; use DTOs.
- Domain exceptions thrown and caught centrally by a global exception handler.
- Every new endpoint needs a tenant-isolation test.
- Never print, log or commit credential values. The Gmail app password for `upcraft.tech@gmail.com` goes only into a git-ignored `.env` (development) or the encrypted sender-account setting (staging, production). Never paste it in chat.
- Password hashing is Argon2id through `DelegatingPasswordEncoder` (BCrypt accepted for verification). This overrides item 4 of `security-logging.md` for this project only. See `docs/decisions/ADR-0009-password-hashing.md`.
- API responses: plain DTOs on success; errors are RFC 9457 `application/problem+json` with `code` (from the `ErrorCode` enum), `traceId` and field `errors`. Lists use `PageResponseDTO`. This overrides the `ApiResponseDTO` wrapper in `api-design.md` and item 4 of `spring-layers.md` for this project only. See `docs/decisions/ADR-0010-api-response-and-error-shape.md`.
- Rules: api-design, spring-layers, java-language, java-naming-structure, database-entities, performance-scalability, security-logging, spring-security, build-resilience, react-nextjs, react-quality, frontend-data-security, terminal-commands, testing, ponytail (manual only).

---

## 7. Docs & Artefacts

- Handoffs: `docs/handoffs/`
- Implementation plans: `docs/plans/`
- Module documentation: `docs/modules/`
- Decisions: `docs/decisions/`
- Completed task logs: `docs/completed task/`

---

## 8. Protected Assets (Do Not Touch)

- `upcraft-agency-os` (read only, never change)
- The upcraft.tech projects: `Upcraft-tech` is the live site per the owner (14-12-2026); how it is deployed is still unknown. Do not edit it until the owner approves the Support page work.
- Market Access (`qa1.topiapi.com`) is read-only reference; never create, save or send anything there, and never store its login.
- Production env and config files (see `.agents/rules/terminal-commands.md` Section 4).
