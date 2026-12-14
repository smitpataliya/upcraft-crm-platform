# 06 — Frontend Stack Decision

Question: which UI library (Material UI, Ant Design, shadcn/ui, others) is best for a sellable, multi-tenant, data-heavy CRM with a Spring Boot backend?

**Recommendation: React + TypeScript + Vite single-page app, with shadcn/ui (Radix) + Tailwind CSS, TanStack Table / Query / Router, React Hook Form + Zod.**
Runner-up, and the one I would pick instead if time-to-first-demo matters more than look and branding: **Ant Design**.

---

## 1. First decision: SPA, not Next.js / SSR

The app is behind a login, has no SEO need, and the API is Spring Boot. A Next.js or TanStack Start server would be a second backend runtime to host, secure and monitor, for no benefit. Build a **Vite SPA**, serve the static files from a CDN or nginx. Keep the public marketing site (upcraft.tech) as a separate project. (agency-os used TanStack Start with SSR; drop that.)

---

## 2. UI library comparison

What this product needs from a UI library: dense data tables with server-side sort/filter/paging, many forms with validation, date-time pickers, multi-selects, drawers and modals, timeline/feed, rich-text email editor, charts, **per-customer branding**, accessibility, and a look that does not scream "default template" when you sell it.

| Criterion | **shadcn/ui + Tailwind** | **Ant Design** | **Material UI (MUI)** | **Mantine** |
|---|---|---|---|---|
| Ready-made CRM components (table, form, filters, tree, upload, timeline, steps) | Partial: you assemble tables/filters on TanStack Table | **Best**: Table, Form, Select, DatePicker, Upload, Timeline, Steps out of the box | Good, but the advanced Data Grid features (grouping, pivot, some export) are in paid tiers | Very good; table is thin (community add-on) |
| Speed to first working screens | Slower at the start (build a DataTable + FilterBar + FormField kit once, about 1–2 weeks) | **Fastest** | Medium | Fast |
| **Per-tenant white-label theming** | **Excellent**: tokens are CSS variables; change at runtime with no rebuild | Good: runtime theme tokens supported | Good, but Material look is recognisable | Good (CSS variables) |
| Visual distinctiveness (does it look like *your* product) | **Highest**: you own every component | Low: unmistakably Ant unless heavily customised | Low–medium: unmistakably Material | Medium |
| Control and lock-in | **Components are copied into your repo**; Radix primitives underneath; nothing to upgrade-break | Library upgrades can be disruptive between major versions | Same | Same |
| Bundle size / performance | Lean (only what you import, Tailwind purges CSS) | Heavier | Heavier | Medium |
| Accessibility | Strong (Radix primitives) | Good | Strong | Strong |
| Cost / licence | Free, MIT | Free, MIT | Core free; **Pro/Premium data grid is paid** | Free, MIT |
| Team familiarity here | **High**: already in agency-os (45 components), admin panel and storefronts | Low | Low | Low |
| Hiring / ecosystem | Very large and growing | Large (strong in enterprise/India/China) | Largest | Smaller |

### 2.1 Why shadcn/ui wins for *this* product

1. **You are selling it.** A customer comparing you to Salesforce, Zoho or HubSpot will notice a stock Ant or Material look. Owning the components lets the product look intentional.
2. **White-label is a feature you can charge for.** CSS-variable tokens make per-tenant colour, radius, font and logo a runtime setting, trivially.
3. **No upgrade cliffs and no paywalled grid.** Nothing between you and your own UI code.
4. **You already know it.** The existing projects use Tailwind + Radix + shadcn components; the learning curve is zero.
5. **TanStack Table** is the most capable headless data-grid, and server-side paging/sorting/filtering (what a CRM needs) is its sweet spot.

### 2.2 The honest cost

You must build, once, a small internal kit: `DataTable` (server-side paging, sort, column visibility, saved filters, cards/table toggle like Market Access), `FilterBar`, `FormField` wrappers, `DateTimePicker`, `MultiSelect`, `EntityPicker` (async search), `Timeline`, `EmptyState`. Budget roughly 1–2 weeks. Ant Design would give you most of that on day one.

### 2.3 What would change my recommendation

- If the goal is a **demo to customers within a few weeks** and a stock enterprise look is acceptable → choose Ant Design (use its runtime theme tokens for tenant colours).
- If the front-end team is mostly Ant-experienced and not Tailwind-experienced → Ant Design.
- MUI and Mantine are not first choice here: MUI's paid grid and Material look work against a CRM; Mantine is good but gives neither Ant's component depth nor shadcn's ownership.

---

## 3. Full frontend stack

| Concern | Choice | Notes |
|---|---|---|
| Language / build | TypeScript (strict), Vite | |
| UI | shadcn/ui on Radix, Tailwind CSS v4, `lucide-react` icons | |
| Routing | **TanStack Router** (file-based, type-safe search params for filters) | Already used in agency-os. React Router 7 is an acceptable alternative. |
| Server state | **TanStack Query** | Caching, invalidation after mutations (e.g. after "Complete follow-up", refetch timeline) |
| Tables | **TanStack Table** | |
| Forms / validation | React Hook Form + Zod | Zod schemas mirror backend Bean Validation |
| **API client** | `openapi-typescript` + `openapi-fetch` (or Orval), generated from the Spring OpenAPI document | Types come from the backend, so frontend and backend cannot drift |
| Rich text (email body, notes) | TipTap | HTML output sanitised on the server too |
| Dates | date-fns (+ tenant timezone setting) | Store UTC, show in tenant/user timezone |
| Charts | Recharts (simple), ECharts if dashboards grow | |
| Client state | Almost none; Zustand for tiny UI state (sidebar, view mode) | |
| i18n | i18next, added from the start for strings | |
| Testing | Vitest + Testing Library, Playwright end-to-end, MSW for API mocks | |
| Quality | ESLint, Prettier (changed files only), strict `tsc` in CI | Workspace rule |

---

## 4. Front-end structure

```
frontend/
  src/
    app/            router, providers, auth guard, tenant/theme provider
    components/ui/  shadcn primitives
    components/kit/ DataTable, FilterBar, FormField, EntityPicker, Timeline ...
    features/
      auth/  business/  contact/  inquiry/  lead/  deal/
      engagement/        <- ONE EngagementPanel used by inquiry, lead and deal pages
      templates/  messaging/  tickets/  master-data/  access/  settings/  dashboard/
    lib/            api client (generated), query keys, formatters, permissions
    styles/         tokens.css (tenant-themable variables)
```

### UX patterns copied from Market Access (they work)

- Every list page: search + status chips + **Cards/Table toggle** + server paging.
- Detail page: header with status, primary actions, then **Overview / Timeline** tabs, and a row of sub-tabs with **count badges** (Follow-up 3, Communication log 12, Email 4, …).
- Overdue follow-ups shown in red; **Complete** as a one-click row action that opens the outcome dialog.
- Timeline filter chips with counts.
- Deal **stage bar** along the top.

### UX improvements over Market Access

- Template picker inside every compose, follow-up and "log message" dialog (G1).
- One unified timeline across inquiry → lead → deal (section 4.1 of the architecture).
- Command palette (`Ctrl+K`) to jump to any business, contact, lead or deal.
- Saved filters/views per user.
- Keyboard-friendly forms, desktop-first but responsive (Market Access blocks small screens).

---

## 5. Screens added 14-12-2026

| Screen | Notes |
|---|---|
| **Support page on upcraft.tech** | Lives in the **upcraft.tech project**, not in the CRM app. Plain React form, calls the public ticket API with the publishable key, Turnstile CAPTCHA, success panel with the ticket number. It can reuse shadcn/Tailwind styling from that site. |
| Ticket list and detail | `DataTable` + status tiles + inline priority menu; detail uses the shared `EngagementPanel` with `parentType = TICKET`. |
| **Master data** | One generic screen: type list on the left, item table on the right (drag to reorder, colour picker, active switch, usage count, CSV import/export). Purpose-built screens for products, pipelines and geography. |
| **Roles and access** | Role list; role editor with the **page × Read/Write switch matrix** grouped by section, "all read / all write" per group, unsaved-changes bar, "view as this role" menu preview. |
| **Users** | Table with inline role dropdown, invite / resend / disable, last-admin guard messages. |

Access-aware UI: `useAccess('LEADS')` returns `{ canRead, canWrite }` from `GET /me/access`; the router hides routes without read access, buttons and forms are disabled or hidden without write access. The backend still enforces everything.
