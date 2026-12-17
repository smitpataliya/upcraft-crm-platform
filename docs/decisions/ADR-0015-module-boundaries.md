# ADR-0015: How module boundaries are declared and enforced

- **Status:** Accepted (17-12-2026). The owner chose "Apply design" for the carry-over step BP-2 (see `docs/plans/17-12-2026 - upcraft-crm-platform_backend-carryover_plan.md`). It refines ADR-0001; it does not replace it.
- **Date:** 17-12-2026
- **Deciders:** Owner, Architect

## Context
ADR-0001 says modules talk only through their public `api` package and that module tests fail the build on a violation. No such test existed until 17-12-2026. When `ApplicationModules.verify()` (Spring Modulith 2.2.0) first ran, it reported 62 distinct uses of a non-exposed type and no dependency cycle. The code keeps layered sub-packages inside each module (`service`, `dto`, `enums`, `access`, `security`), and Modulith counts only the module's root package as public.

## Decision Drivers
- A small diff with no behaviour change; the build must fail on a real violation; the public surface of each module must be small and written down.

## Options Considered
1. **Expose whole packages** with `@NamedInterface` on a package. Rejected: it would also expose internals (for example `iam.security.TenantContextFilter`, `SessionValidityCache`).
2. **Move the shared types to each module's root package.** Rejected: a much larger diff and many import changes for no behaviour gain.
3. **(Selected) Expose single types** with `@NamedInterface("api")` on the type, plus `package-info.java` per module.

## Decision
1. Each top-level package under `com.upcraft.crm` is a module: `audit`, `business`, `contact`, `iam`, `notification`, `platform`, `common`.
2. `common` and `platform` are the shared kernel: `@ApplicationModule(type = OPEN)`. They must not depend on any other module.
3. A type that another module may use is marked `@NamedInterface("api")` on the type itself. Today there are 13: `AuditAction`, `AuditEntityType`, `AuditLogService`; `AccessLevel`, `PageCode`, `RequiresAccess`, `AuthenticatedUser`, `CurrentUserResolver`; `InvitationEmail`, `InvitationEmailSender`; `BusinessDependents`, `BusinessReferenceService` and its nested `BusinessReference`.
4. Each module lists its allowed dependencies in `package-info.java`, by interface where it uses one: `audit` to `common`; `business` to `audit::api`, `iam::api`, `common`; `contact` to `business::api`, `audit::api`, `iam::api`, `common`; `iam` to `audit::api`, `notification::api`, `platform`, `common`. `notification`, `common` and `platform` import nothing from other modules.
5. Adding a new cross-module use means adding an annotation and, if needed, an allowed dependency in the same change, with a reason in the pull request. `ModularityTest` fails the build otherwise.

## Consequences
- **Positive:** the rule is checked on every `mvn test`, without Spring or Docker (about 5 seconds). Two negative controls on a fixture app (`src/test/java/com/fixture/modularity`) prove the check can fail. The dependency direction is now written in code, not only in a document.
- **Negative / trade-offs:** `common` and `platform` are open, so any module may use anything in them; the check cannot stop a misuse inside them. Annotations sit in main code and every new cross-module type needs one. A stale annotation is not detected (a type marked `api` that nobody uses).
- **Open:** ArchUnit layer rules (controller, service, repository direction) are not part of this step (carry-over item BP-3, only if the owner asks).

## Follow-up & Verification
`ModularityTest` (3 tests) and the full backend suite (199 tests, 0 failures, 17-12-2026). The Phase 0 acceptance criterion AC-15 is met by this test.
