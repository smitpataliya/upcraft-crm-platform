import {
  Building2,
  CalendarCheck,
  Contact,
  Inbox,
  LayoutDashboard,
  ListChecks,
  ListOrdered,
  ShieldCheck,
  Users,
} from 'lucide-react';
import type { ComponentType } from 'react';

/**
 * Page codes currently implemented in the frontend application.
 */
export type BuiltPageCode =
  | 'DASHBOARD'
  | 'INQUIRIES'
  | 'BUSINESSES'
  | 'CONTACTS'
  | 'QUERY_TYPES'
  | 'FOLLOW_UP_LISTS'
  | 'USERS'
  | 'ROLES_AND_ACCESS';

/**
 * Navigation route paths for built screens.
 */
export type BuiltPagePath =
  | '/'
  | '/inquiries'
  | '/businesses'
  | '/contacts'
  | '/master/query-types'
  | '/master/follow-up-lists'
  | '/users'
  | '/roles';

/**
 * Definition of a built screen in the frontend feature registry.
 */
export interface BuiltFeatureEntry {
  pageCode: BuiltPageCode;
  to: BuiltPagePath;
  labelKey: string;
  icon: ComponentType<{ className?: string; 'aria-hidden'?: boolean }>;
}

/**
 * Small feature registry listing only screens that exist in this release.
 * Sidebar navigation intersects this registry with GET /api/v1/pages and GET /api/v1/me/access.
 */
export const BUILT_FEATURE_REGISTRY: Readonly<Record<BuiltPageCode, BuiltFeatureEntry>> = {
  DASHBOARD: {
    pageCode: 'DASHBOARD',
    to: '/',
    labelKey: 'shell.pages.DASHBOARD',
    icon: LayoutDashboard,
  },
  INQUIRIES: {
    pageCode: 'INQUIRIES',
    to: '/inquiries',
    labelKey: 'shell.pages.INQUIRIES',
    icon: Inbox,
  },
  BUSINESSES: {
    pageCode: 'BUSINESSES',
    to: '/businesses',
    labelKey: 'shell.pages.BUSINESSES',
    icon: Building2,
  },
  CONTACTS: {
    pageCode: 'CONTACTS',
    to: '/contacts',
    labelKey: 'shell.pages.CONTACTS',
    icon: Contact,
  },
  QUERY_TYPES: {
    pageCode: 'QUERY_TYPES',
    to: '/master/query-types',
    labelKey: 'shell.pages.QUERY_TYPES',
    icon: ListChecks,
  },
  FOLLOW_UP_LISTS: {
    pageCode: 'FOLLOW_UP_LISTS',
    to: '/master/follow-up-lists',
    labelKey: 'shell.pages.FOLLOW_UP_LISTS',
    icon: ListOrdered,
  },
  USERS: {
    pageCode: 'USERS',
    to: '/users',
    labelKey: 'shell.pages.USERS',
    icon: Users,
  },
  ROLES_AND_ACCESS: {
    pageCode: 'ROLES_AND_ACCESS',
    to: '/roles',
    labelKey: 'shell.pages.ROLES_AND_ACCESS',
    icon: ShieldCheck,
  },
};

/**
 * Built screen entry that is available to every signed-in tenant member without a PageCode right.
 */
export interface SignedInNavigationEntry {
  id: string;
  to: '/follow-ups';
  labelKey: string;
  icon: ComponentType<{ className?: string; 'aria-hidden'?: boolean }>;
}

/**
 * Navigation group available to all signed-in members above page-permission groups.
 */
export interface SignedInNavigationGroup {
  groupCode: 'MY_WORK';
  entries: SignedInNavigationEntry[];
}

/**
 * Personal workspace navigation entries that have no page code in GET /api/v1/pages.
 */
export const SIGNED_IN_NAVIGATION_GROUPS: readonly SignedInNavigationGroup[] = [
  {
    groupCode: 'MY_WORK',
    entries: [
      {
        id: 'MY_FOLLOW_UPS',
        to: '/follow-ups',
        labelKey: 'shell.myFollowUps',
        icon: CalendarCheck,
      },
    ],
  },
];

/**
 * Checks whether a page code from GET /api/v1/pages corresponds to a built frontend screen.
 */
export function isBuiltPageCode(pageCode: string): pageCode is BuiltPageCode {
  return Object.prototype.hasOwnProperty.call(BUILT_FEATURE_REGISTRY, pageCode);
}
