# ADR-0005 — Transactional outbox and public inquiry API

- Status: Accepted by the owner, 14-12-2026
- Date: 2026-12-14

## Context
The upcraft.tech form must create an inquiry and trigger an email notification. SMTP can be slow or down; the form must not fail or lose data because of it.

## Options
1. Send the email inside the request.
2. Fire-and-forget async method (in-memory).
3. Write the inquiry and an outbox row in one transaction; a worker sends the email with retries.
4. Kafka/RabbitMQ from the start.

## Decision
Option 3 (outbox in PostgreSQL, claimed with `FOR UPDATE SKIP LOCKED`, exponential backoff, dead-letter state). Public endpoint authenticated by a **scoped publishable API key** (`inquiries:create`), origin allow-list, rate limit, CAPTCHA and `Idempotency-Key`. Sender credentials are per-tenant, encrypted at rest.

## Consequences
+ No lost inquiries; email failures are visible and retryable; same mechanism later drives webhooks and reminders.
− A few seconds of email delay; one more table and worker to operate.
− A browser-visible key can be abused: bounded by scope, origin, rate limit and CAPTCHA.

Would change if: event volume or fan-out outgrows a database-backed queue; swap the relay target to a broker without touching domain code.
