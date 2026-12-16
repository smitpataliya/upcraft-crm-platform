# ADR-0011: Business provisioning (command entry point, one privileged create function)

- **Status:** Accepted 15-12-2026 (owner approved the plan and this ADR; implemented and tested; committed in `b807a51`; security review of the step done 15-12-2026 and its Medium and quick Low findings fixed 16-12-2026, see section 15 of the provisioning plan)
- **Date:** 15-12-2026
- **Deciders:** Owner, Architect

## Context
A sold business must be created together with its Admin (doc 10 rule 1). The web application connects as `app_runtime`, which cannot insert into the global tables `tenant` and `app_user` (ADR-0008). Doc 05 lists `POST /admin/v1/tenants` for a platform console, but no platform-operator identity exists, and email sending (outbox, sender accounts) is not built.

## Decision Drivers
Tenant isolation first; smallest attack surface before a platform console exists; one code path that also serves a later HTTP endpoint and self-serve sign-up; no new dependency.

## Options Considered
1. **Grant INSERT on `tenant` and `app_user` to `app_runtime`.** Rejected: any application bug can create tenants and accounts.
2. **SECURITY DEFINER function `platform_create_business_and_buyer` (selected).** Inserts exactly one `tenant` and one `app_user` (INVITED, no password); everything tenant-scoped (role, membership, invitation) is written by normal code under Row-Level Security in the same transaction.
3. **Second database role and datasource used only by the command.** Strongest isolation, rejected for now: second credential and configuration for a one-operator tool. Revisit when the platform console is built.

Entry point: a command-line step (profile `provision`, no web server) instead of an HTTP endpoint, chosen by the owner. The same `ProvisioningService` serves a later `/admin/v1` endpoint.

## Decision
- The function runs with the owner's rights, pins `search_path = pg_catalog, pg_temp`, qualifies table names, and is guarded by `SecurityDefinerGuardTest`.
- The buyer is invited, never given a password by the operator: a single-use invitation (256-bit token, SHA-256 hash stored, 3 days by default and between 1 hour and 30 days by setting; changed from 7 days after the security review, because a re-invite command now replaces a lost or expired link) lets the buyer set it. The link (URL fragment) is printed once to the operator's terminal and never logged.
- Invitation acceptance finds the invitation through a second SECURITY DEFINER lookup function (the tenant is unknown before the token is read, same pattern as API keys), then works under the found tenant.
- `tenant_membership` gets `membership_status` (INVITED, ACTIVE, DISABLED) and `role_id`; only ACTIVE memberships can sign in.

## Consequences
- **Positive:** runtime grants on global tables stay unchanged; the web process cannot make a tenant that can read anything; no operator login to defend; the HTTP endpoint later is thin.
- **Negative / Trade-offs:** the owner needs server access to create a business; the link depends on how the operator delivers it; an existing-account buyer is refused until the invite-member step; no audit table yet (events are logged by id); doc 05's endpoint is deferred.

## Follow-up & Verification
Tests P-1 to P-12 in `docs/plans/15-12-2026 - upcraft-crm-platform_iam-provisioning_plan.md`; security review of the step before commit; revisit option 3 when the platform console is designed. Narrow `app_user` UPDATE to the columns login needs (column-level grants) in a later migration.
