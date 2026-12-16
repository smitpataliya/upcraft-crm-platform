# Completed task: frontend shell, sign-in, Users and Roles screens

Date: 16-12-2026. Plan: `docs/plans/16-12-2026 - upcraft-crm-platform_frontend-shell_plan.md`. Branch `feat/development`.

| Step | What | Commit |
|---|---|---|
| S0 | OpenAPI snapshot from the backend test | (earlier, `c06fff7`) |
| S1 | Scaffold, pipeline, review fixes (real `tsc -b`, self-hosted fonts) | `94aa4cb`, `ba84e67` |
| S2 | Kit and shell, accessible navigation drawer | `22514bd` |
| S3 | Auth and session, no double refresh, safe redirects, sign-out failure | `b33cbef` |
| S4 | Access-aware menu, honest 403, rights reload | `0a3fcdc` |
| S5 | Users screen | `364b4a0` |
| S6 | Roles and access screen; fonts blocked by page policy fixed | `8907a5f` |
| S7 | Tests, accessibility fixes, README, smoke script | `3567fac`, `d77b164` |
| S8 | Code and security review, all findings fixed, final docs | `58cfe75`, `b4fdafa`, `bca6904`, this docs commit |

Result: 157 tests in 30 files pass; typecheck, lint, format check, `api:check` and build pass; 9 review findings fixed (3 important, 6 lower; one examined and kept).

Smoke test F-14: 6 of 6 against the real backend (Claude's local PostgreSQL and mail catcher); owner's run on the Docker set-up still to do. Not verified: screen reader, Firefox, Safari and 400% zoom. See `docs/handoffs/16-12-2026 - upcraft-crm-platform_frontend-shell_handoff.md`.
