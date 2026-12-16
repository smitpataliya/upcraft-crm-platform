# ADR-0014: Business and Contact (CRM organization and its people)

- **Status:** Accepted (17-12-2026). Proposed 16-12-2026 and built on the recommended answers; the owner confirmed all six (C-D1 to C-D6) as recommended on 16-12-2026 and accepted the ADR with "Approve defaults" on 17-12-2026. The wording of C-D1 on the sign-in screen (rename to "Choose a workspace") is a separate frontend item, still waiting for the owner.
- **Date:** 16-12-2026
- **Deciders:** Owner, Architect

## Context
Business, Contact, Inquiry, Lead, Deal and Ticket all hang on one organization and the people at it (doc 02 B1 to B3, doc 04 section 3.2). The word "business" already means the buyer's own company (tenant) in sign-in, provisioning and the audit log. The master lists (business type, contact traits) are not built. Contacts are personal data of people who are not users of the product.

## Decision
1. **Naming (C-D1):** the CRM organization keeps the name Business (table `business`, `/businesses`, page `BUSINESSES`, packages `business` and `contact`). In new code the buyer's company is called tenant or workspace. Audit constants are `CRM_BUSINESS_*` and `CONTACT_*` so they never clash with `BUSINESS_PROVISIONED`.
2. **Storage:** two tenant tables with Row-Level Security (enabled and forced), soft delete, optimistic locking, and a composite foreign key `(business_id, tenant_id)` so a contact can never point at another workspace's business. The runtime role gets SELECT, INSERT and UPDATE only.
3. **Masters deferred (C-D2):** no business type yet (a nullable column arrives with the master step). The eight contact traits are a code enum, stored as `text[]` and checked by the service and by a database check constraint.
4. **Delete (C-D3):** Deactivate (`is_active`) always works; Delete is a soft delete, refused with `BUSINESS_HAS_CONTACTS` while contacts exist. No contact can be created under an inactive business.
5. **Duplicates (C-D4):** no unique rule on name or email; email is stored lower case and indexed. Duplicate warnings and merge come later (B4).
6. **A contact stays with its business (C-D5):** the business cannot be changed after creation.
7. **Search (C-D6):** case-insensitive "contains" with `like` metacharacters escaped; no `pg_trgm` until the migration role's right to create it is verified.
8. **Dependencies:** the contact module depends on the business module (through `BusinessReferenceService`); the business module learns what depends on it through `BusinessDependents`, implemented by the contact module, so there is no cycle.
9. **Privacy:** audit entries and logs carry ids and field names, never values.

## Consequences
- Positive: the first CRM module sets the pattern (paging, filter, sort allow-list, version conflicts, audit by field name, tenant tests per endpoint) for Inquiry, Lead, Deal and Ticket.
- Negative / trade-offs: no business type or owner yet; `PATCH` needs the whole field set; unknown request fields are ignored (the application does this everywhere); search will not scale past tens of thousands of rows without a trigram index.
- Open: whether to reject unknown request fields globally, and whether the eight traits must become tenant-editable.
