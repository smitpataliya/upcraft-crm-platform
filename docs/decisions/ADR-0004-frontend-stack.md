# ADR-0004 — Frontend: Vite SPA with shadcn/ui, Tailwind and TanStack

- Status: Accepted by the owner, 14-12-2026
- Date: 2026-12-14

## Context
Data-dense CRM, sold to customers, per-tenant branding wanted, Spring Boot API, team already uses Tailwind and shadcn components.

## Options
shadcn/ui + Tailwind; Ant Design; Material UI; Mantine. Full comparison in `06-frontend-stack.md`.

## Decision
React + TypeScript + Vite single-page app; shadcn/ui (Radix) + Tailwind v4; TanStack Router, Query and Table; React Hook Form + Zod; API client generated from the backend OpenAPI document.

## Consequences
+ Distinctive, white-labelable UI with runtime CSS-variable theming; no paywalled grid; no major-version UI upgrade cliffs; team already fluent.
− About 1–2 weeks to build the internal kit (DataTable, FilterBar, pickers) that Ant Design provides ready-made.
− SPA means public pages are not server-rendered (acceptable: app is behind login; marketing site is separate).

Would change if: first customer demo is needed within a few weeks and a stock look is acceptable (then Ant Design).
