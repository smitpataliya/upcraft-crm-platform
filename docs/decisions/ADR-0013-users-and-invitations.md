# ADR-0013: Members, invitation delivery by email and the last-admin guard

- **Status:** Accepted (16-12-2026). The owner answered the four design questions as recommended and approved the plan. Built; one deviation: the signed-in accept endpoint is `POST /api/v1/auth/accept-invitation/signed-in` (not `/invitations/accept`), because paths outside `/api/v1/auth/` require a chosen business and a person in several businesses has not chosen one yet.
- **Date:** 16-12-2026
- **Deciders:** Owner, Architect

## Context
Doc 10 lets the Admin of a business invite people, change their role, and disable them, and says a business must always keep one active Admin (rule 3). Provisioning (ADR-0011) and the access matrix (ADR-0012) built the tables, the Admin role and the audit log, but nothing yet changes a membership after it is created. Three facts from the code shape the design:

1. The backend has **no mail library and no sender**. An invitation can only reach a person if the API returns the link to the Admin, or if we send it.
2. `app_user` is **global** (one login identity across businesses) and the runtime database role has no INSERT on it. The only public way to set a first password is a token, `POST /auth/accept-invitation`, which sets the password of whichever account the token belongs to.
3. Two Admins changing each other at the same moment would each see "two Admins" and leave none, unless the changes are serialised.

## Decision Drivers
A tenant Admin must never be able to take over or learn about an account that belongs to someone else. A business must not be left without an Admin. Disabling a member must take effect fast. No new library without approval (granted for the mail starter by the owner's answer). The server, not the screen, enforces every rule.

## Options Considered

**Invitation delivery**
1. **Return the link to the Admin once.** Rejected. The Admin would hold a token that sets the password of a global account, including a buyer still waiting in another business, and would see that the account exists.
2. **Email the link to the invitee (Selected)**, through a small `InvitationEmailSender` interface so the provider can change. The first implementation uses Spring's `JavaMailSender` (`spring-boot-starter-mail`). Its weakness is a Gmail sender: a daily send cap and delivery that can fail. The interface and a visible "sent / not sent" answer limit the damage.

**Invitee who already has an account**
1. **Add them straight away.** Rejected: no consent, and the Admin's answer would reveal that the account exists.
2. **Emailed link that works only while signed in as that account (Selected):** new authenticated endpoint `POST /invitations/accept` with the token; the server checks that the token's account is the caller.

**Last-admin guard**
1. **Count in the service only.** Rejected: racy and bypassable by a future code path.
2. **Lock the business's Admin role row, count, change; plus a database trigger that repeats the check under the same lock (Selected).** Follows V5, where a trigger backs the admin-only rule.
3. **Trigger only.** Rejected: without a lock the trigger has the same race.

## Decision
- **Members** are the existing `tenant_membership` rows. States: `INVITED`, `ACTIVE`, `DISABLED`. Transitions are in the plan (section 8). A member that never accepted cannot be enabled; it is re-invited instead.
- **Endpoints** (all `/api/v1`, page `USERS`, admin-only): `GET /members`, `POST /members`, `PATCH /members/{id}` (role and / or status, with the membership `version`), `POST /members/{id}/resend-invite`, `DELETE /members/{id}/invitation` (revoke). Plus the authenticated `POST /invitations/accept`.
- **New accounts** are created by a `SECURITY DEFINER` function (`create_invited_account`), callable only with a business bound, the same pattern as `platform_create_business_and_buyer`. It returns the account id and whether it was created; the HTTP answer never shows the difference.
- **Email** carries the link; the token is in the URL fragment, never logged and never in the audit log. A failed send does not roll back the invitation: the response says `invitationEmailSent: false` and the Admin can resend.
- **Abuse limits** (database-counted, so they hold across servers): most members per business, most invitations per business per day, and a cooldown between resends of one member.
- **Last admin:** the service locks the system role row of the business (`PESSIMISTIC_WRITE`), counts ACTIVE Admin memberships after the change, and refuses with 409 `LAST_ADMIN_REQUIRED`. Trigger `trg_tenant_membership_keep_admin` (migration V6) takes the same lock and refuses the same change from plain SQL.
- **Caches:** every membership change forgets the business in `CallerAccessCache` (exists) and in `SessionValidityCache` (new `forgetBusiness`), so a disabled or demoted member loses access at once on this server and within the cache lifetime (15 s) on another.
- **Least privilege:** V6 replaces the table-wide UPDATE on `tenant_membership` with column-limited UPDATE (role, status, login time, audit columns, version). `tenant_id` and `user_id` can no longer be changed by the application.
- **Audit:** `MEMBER_INVITED`, `MEMBER_INVITATION_RESENT`, `MEMBER_INVITATION_REVOKED`, `MEMBER_ROLE_CHANGED`, `MEMBER_DISABLED`, `MEMBER_ENABLED` on entity type `MEMBERSHIP`. Ids and role ids only, never an email address.

## Consequences
- **Positive:** the Admin never holds a usable token; an existing account cannot be added without consent; the last-admin rule holds under concurrency and from SQL; disabled members lose access promptly.
- **Negative / trade-offs:** a new dependency and mail configuration (the Gmail app password lives only in a git-ignored `.env` that the owner creates). Sending mail inside the request adds the SMTP time (connect and read timeouts bounded; not measured) to `POST /members` and resend. Gmail's daily limit caps invitations across all businesses until the sender is changed. An invitee whose account has no active business at all cannot sign in (login answers 403 `NO_ACTIVE_BUSINESS`) and so cannot use the sign-in-and-accept link; recorded as a known limit. There is still no password reset.

## Follow-up and verification
Acceptance tests U-1 to U-20 in the plan, including a real concurrent last-admin test and a check that no email address or token reaches the audit log or the test logs. Revisit the sender when the platform console or a transactional email provider is chosen.
