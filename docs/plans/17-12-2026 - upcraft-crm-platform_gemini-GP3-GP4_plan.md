# upcraft-crm-platform — GP-3 and GP-4 Plan (Bulk Mail Design & Dependabot Config)

- **Date:** 17-12-2026
- **Project:** `upcraft-crm-platform`
- **Task level:** T1 (Bounded documentation and CI config task: zero Java/SQL/frontend code edits)
- **Rules:** [17-12-2026 - upcraft-crm-platform_gemini-backend-common-rules.md](file:///d:/Upcraft/workspace/upcraft-crm-platform/docs/plans/17-12-2026%20-%20upcraft-crm-platform_gemini-backend-common-rules.md)

## 1. Sources & URLs Read (Read-date: 2026-12-17)

- Dependabot options reference: `https://docs.github.com/en/code-security/dependabot/dependabot-version-updates/configuration-options-for-the-dependabot-yml-file` (read 2026-12-17)
- Consumer Gmail sending limits: `https://support.google.com/mail/answer/22839` (read 2026-12-17). The page names 500 emails/day and 500 recipients per email and gives no SMTP-specific figure; the earlier "100/day" figure was not on the page and was removed.
- Google Workspace Gmail sending limits: `https://knowledge.workspace.google.com/admin/gmail/gmail-sending-limits-in-google-workspace` (redirected from `https://support.google.com/a/answer/166852`; read 2026-12-17 from an extracted summary)
- Google Workspace SMTP relay limits: `https://knowledge.workspace.google.com/admin/gmail/advanced/route-outgoing-smtp-relay-messages-through-google` (redirected from `https://support.google.com/a/answer/2956491`; read 2026-12-17 from an extracted summary)
- Amazon SES sending quotas: `https://docs.aws.amazon.com/ses/latest/dg/manage-sending-quotas.html` and `https://docs.aws.amazon.com/ses/latest/dg/quotas.html` (read 2026-12-17)
- Postmark limits: `https://postmarkapp.com/developer/api/overview` and `https://postmarkapp.com/developer/user-guide/send-email-with-api/batch-emails` (read 2026-12-17); only message size and batch limits are stated there, the rest is marked not verified
- India DPDP Act, 2023 (MeitY PDF): `https://www.meity.gov.in/static/uploads/2024/06/2bf1f0e9f04e6fb4f8fef35e82c42aa5.pdf` (HTTP 403 to an automated fetch on 2026-12-17: **not verified**, owner to open and confirm)
- UK ICO PECR electronic mail marketing: `https://ico.org.uk/for-organisations/direct-marketing-and-privacy-and-electronic-communications/guide-to-pecr/electronic-and-telephone-marketing/electronic-mail-marketing/` (read 2026-12-17)
- EU ePrivacy Directive & GDPR (EUR-Lex): `https://eur-lex.europa.eu` (root site only, exact pages not read: **not verified**)
- US FTC CAN-SPAM compliance guide: `https://www.ftc.gov/business-guidance/resources/can-spam-act-compliance-guide-business` (read 2026-12-17)

## 2. Acceptance Criteria

### GP-3: `docs/11-bulk-mail.md`
- [x] **GP3-1** All 15 headings exist in exact order. Verified by Python regex scan (`re.findall(r'^## \d+\..*')`).
- [x] **GP3-2** Every Gmail/provider number carries its source URL and read-date (`2026-12-17`) in the same row or sentence, or says `"not verified"`.
- [x] **GP3-3** Every statement about the current system names the source file and matches it.
- [x] **GP3-4** Document contains zero real email addresses, zero secrets, and zero phone numbers. Verified by Python regex check (`EMAILS: []`).
- [x] **GP3-5** Section 14 has at most 7 open questions (7 questions), each with a recommended default and evidence that would change it.

### GP-4: `.github/dependabot.yml`
- [x] **GP4-1** File parses as valid YAML (`yaml.safe_load`), has `version: 2`, and has exactly three `updates` entries (`maven` in `/backend`, `npm` in `/frontend`, `github-actions` in `/`).
- [x] **GP4-2** Each entry has a `weekly` schedule, `timezone: "Asia/Kolkata"`, `open-pull-requests-limit: 3`, a `minor`/`patch` group, and no auto-merge or reviewers.
- [x] **GP4-3** Final report states plainly that Dependabot starts only after `.github/dependabot.yml` is on the repository default branch, lists the missing labels to create, and records YAML parse verification.

## 3. Files Created
- `docs/11-bulk-mail.md`
- `.github/dependabot.yml`
- `docs/plans/17-12-2026 - upcraft-crm-platform_gemini-GP3-GP4_plan.md`
