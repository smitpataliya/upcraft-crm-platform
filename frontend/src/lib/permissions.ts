import { Building2, Contact, LayoutDashboard, ShieldCheck, Users } from 'lucide-react';
import type { ComponentType } from 'react';

/**
 * Page codes currently implemented in the frontend application.
 */
export type BuiltPageCode = 'DASHBOARD' | 'BUSINESSES' | 'CONTACTS' | 'USERS' | 'ROLES_AND_ACCESS';

/**
 * Navigation route paths for built screens.
 */
export type BuiltPagePath = '/' | '/businesses' | '/contacts' | '/users' | '/roles';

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
 * Checks whether a page code from GET /api/v1/pages corresponds to a built frontend screen.
 */
export function isBuiltPageCode(pageCode: string): pageCode is BuiltPageCode {
  return Object.prototype.hasOwnProperty.call(BUILT_FEATURE_REGISTRY, pageCode);
}
