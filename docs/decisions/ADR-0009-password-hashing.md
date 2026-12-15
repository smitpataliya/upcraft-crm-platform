# ADR-0009: Password hashing with Argon2id

- **Status:** Accepted by the owner, 14-12-2026
- **Date:** 14-12-2026
- **Deciders:** Owner, Architect

## Context
The workspace rule `security-logging.md` (item 4) says "Hash passwords with BCrypt". The CRM design (doc 03 section on authentication, doc 04 `app_user.password_hash`, Phase 0 plan) specifies Argon2id. The conflict was found on 14-12-2026 while closing the spike. The CRM platform is sold to other businesses, so how passwords are stored will be asked about in their security reviews.

## Decision Drivers
- OWASP's first-choice password hashing algorithm is Argon2id; BCrypt is the accepted fallback (cost 10 or higher).
- No new dependency without approval (workspace rule).
- The decision must be reversible without forcing a password reset for every user.

## Options Considered
1. **BCrypt (cost 12 or higher).** Follows the rule as written, needs no dependency, same as `makerman_clothing` and `Upcraft-PG`. Only the first 72 bytes of a password count, so a length cap is needed. Weaker against GPU cracking than Argon2id. Not selected.
2. **Argon2id through Spring's `DelegatingPasswordEncoder` (selected).** Argon2id is the default for new hashes; BCrypt hashes stay valid for verification. Each stored hash carries its algorithm prefix, so the algorithm can change later and old hashes can be upgraded when a user logs in.

## Decision
Use Argon2id for all new password hashes, through `DelegatingPasswordEncoder` with BCrypt accepted for verification. The workspace rule is overridden for this project only; the exception is recorded in the project `AGENTS.md`, section 6. The shared `agent-kit` rule is not edited.

## Consequences
- **Positive:** the stronger current default; matches the design docs; the algorithm can be changed later without a mass password reset.
- **Negative / trade-offs:** one new dependency (BouncyCastle, which Spring Security's `Argon2PasswordEncoder` is believed to need; to be confirmed against the Spring Security version in the Boot 4.0.10 BOM); one documented rule exception; each login uses memory (about 19 MiB at OWASP's minimum settings), so concurrent logins must be bounded by the login rate limit and account lockout already in the plan.

## Implementation record (15-12-2026)
- Dependency confirmed with the owner on 15-12-2026: `org.bouncycastle:bcprov-jdk18on` 1.87 (pinned; not in the Boot 4.0.10 BOM). The tests pass with it on Spring Security 7.0.9.
- Parameters: Argon2id, 19456 KiB memory, 2 iterations, 1 lane, 16-byte salt, 32-byte hash (OWASP minimum), set in `crm.security.argon2-*`.
- Measured on the developer PC (7 runs): median 54 ms to hash, 55 ms to check. Not measured on server hardware or with parallel logins; memory use per login is about 19 MiB, so concurrent logins are bounded only by account lockout until a per-IP limit is added.

## Follow-up & Verification
- At the IAM step: confirm the dependency and its exact version with the owner before adding it (pinned, scanned).
- Choose the Argon2id parameters by measuring login time and memory on the target hardware, not by guessing; record the numbers here.
- Tests: a new hash starts with the Argon2 prefix; a BCrypt hash still verifies; a wrong password fails; a hash needing an upgrade is re-hashed on successful login; no password or hash appears in logs.
