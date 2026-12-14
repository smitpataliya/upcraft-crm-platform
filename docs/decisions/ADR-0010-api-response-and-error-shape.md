# ADR-0010: API response and error shape (problem-details, plain DTOs)

- **Status:** Accepted by the owner, 14-12-2026
- **Date:** 14-12-2026
- **Deciders:** Owner, Architect

## Context
The workspace rules `api-design.md` (response wrapper section) and `spring-layers.md` (item 4) wrap every response, success and error, in `ApiResponseDTO<T>` with success, message, data and timestamp; errors add `errorCode` and `traceId`. The CRM design (doc 05, section 1) uses plain response DTOs on success and RFC 9457 `application/problem+json` for errors. The conflict was found on 14-12-2026 while closing the spike. The `api-design.md` rule itself says to follow the error shape the project already uses if one exists.

The CRM platform exposes a public API (`/public/v1`, API-key) that systems outside our control will call, starting with upcraft.tech inquiries. A response shape is hard to change once outside clients depend on it.

## Decision Drivers
- A standard shape is easier for third-party callers and generic HTTP tooling.
- The generated TypeScript client should not need to unwrap every response.
- Spring has built-in `ProblemDetail` support, so no new dependency.
- Keep the intent of the rule: stable error codes, trace id, no leaked internals.

## Options Considered
1. **`ApiResponseDTO` on every response (workspace rule as written).** No exception needed and consistent with other Upcraft backends. Rejected for this project: every public API caller must handle a custom envelope, and every client call unwraps `.data`. Not measured; the client cost is based on how generic wrappers work, not on a test.
2. **RFC 9457 problem-details for errors, plain DTOs on success (selected).**

## Decision
- Success: the response DTO itself, with the HTTP status carrying success. No `ApiResponseDTO` envelope. DELETE returns 204 with no body.
- Errors: RFC 9457 `application/problem+json`. Members: `type`, `title`, `status`, `detail`, plus the extension members `code` (from the `ErrorCode` enum, never a hardcoded string), `traceId`, and `errors` (field errors for validation failures). Never a stack trace or internal class name.
- Lists: `PageResponseDTO<T>` as in `api-design.md` (`content`, `totalElements`, `totalPages`, `currentPage`, `pageSize`) with the `page`, `size`, `sortBy` and `sortDirection` parameters. Cursor paging stays for timelines and message history (the rule does not cover it). Doc 05 is updated to match.
- Two exceptions to the workspace rules, for this project only: the success wrapper in `api-design.md`, and `spring-layers.md` item 4 (`ResponseEntity<ApiResponseDTO<T>>`). Controllers return `ResponseEntity<T>` with the DTO. The shared `agent-kit` rules are not edited. Recorded in the project `AGENTS.md`, section 6.

## Consequences
- **Positive:** a standard error shape for the public API; clean generated client types without unwrapping; built-in Spring support; the `ErrorCode` enum and `traceId` of the rule are kept.
- **Negative / trade-offs:** the CRM differs from the other Upcraft backends, so shared frontend helpers or review skills that expect the envelope will flag it or not apply; two documented rule exceptions.

## Follow-up & Verification
- `api-contract` (IAM step) defines the exact problem-details members and the `ErrorCode` list before controllers are written.
- Tests: a validation failure returns `application/problem+json` with `code`, `traceId` and field `errors`; an unknown error returns a generic body with no stack trace or class name; the OpenAPI document describes the error schema; the generated TypeScript client compiles against it.
- If a shared frontend layer or tooling across Upcraft backends turns out to depend on the envelope, revisit this ADR.
