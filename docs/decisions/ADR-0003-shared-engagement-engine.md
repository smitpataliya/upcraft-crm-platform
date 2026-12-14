# ADR-0003 — One engagement engine for inquiry, lead and deal

- Status: Accepted by the owner, 14-12-2026
- Date: 2026-12-14

## Context
Inquiry, lead and deal pages must offer identical follow-ups, communication logs, messages, notes, attachments, responsible persons and history. Market Access offers these on leads and deals but not on inquiries.

## Options
1. Separate tables and services per parent.
2. One nullable foreign key per parent with a check constraint.
3. `parent_type` + `parent_id` polymorphic reference, validated by one resolver.

## Decision
Option 3, with `history_event` and `message` as append-only tables and `lead.source_inquiry_id` / `deal.source_lead_id` for lineage so a deal's timeline includes its ancestors.

## Consequences
+ One implementation and one UI panel for all parents; new parent types (for example a support ticket) are cheap.
− No database foreign key to the parent. Mitigation: parent-existence check inside the tenant on every write, nightly orphan report, composite index `(tenant_id, parent_type, parent_id, …)`.

Would change if: orphan rows appear in practice; then add per-parent FKs (option 2) without changing the API.
