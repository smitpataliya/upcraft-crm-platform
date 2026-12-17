export interface BusinessesQueryFilters {
  searchText?: string;
  active?: boolean;
  page: number;
  size: number;
  sortBy: string;
  sortDirection: string;
}

export interface ContactsQueryFilters {
  searchText?: string;
  businessId?: string;
  active?: boolean;
  unsubscribedOnly?: boolean;
  page: number;
  size: number;
  sortBy: string;
  sortDirection: string;
}

export interface FollowUpsQueryFilters {
  bucket?: string;
  assigneeId?: string;
  page: number;
  size: number;
}

/**
 * Centralized TanStack Query keys for the application.
 * Keys never include access tokens, invitation tokens, passwords, or email addresses.
 * Tenant-owned CRM collections include tenantId so switching workspaces never shows stale tenant rows.
 */
export const queryKeys = {
  me: () => ['me'] as const,
  myAccess: () => ['me', 'access'] as const,
  pages: () => ['pages'] as const,
  members: () => ['members'] as const,
  roles: () => ['roles'] as const,
  roleDetail: (roleId: string) => ['roles', roleId] as const,
  businessesScope: (tenantId: string) => ['businesses', tenantId] as const,
  businessesList: (tenantId: string, filters: BusinessesQueryFilters) =>
    ['businesses', tenantId, 'list', filters] as const,
  businessDetail: (tenantId: string, businessId: string) =>
    ['businesses', tenantId, 'detail', businessId] as const,
  businessSummary: (tenantId: string, businessId: string) =>
    ['businesses', tenantId, 'summary', businessId] as const,
  businessContacts: (tenantId: string, businessId: string) =>
    ['businesses', tenantId, 'contacts', businessId] as const,
  contactsScope: (tenantId: string) => ['contacts', tenantId] as const,
  contactsListScope: (tenantId: string) => ['contacts', tenantId, 'list'] as const,
  contactsList: (tenantId: string, filters: ContactsQueryFilters) =>
    ['contacts', tenantId, 'list', filters] as const,
  contactDetail: (tenantId: string, contactId: string) =>
    ['contacts', tenantId, 'detail', contactId] as const,
  masterTypes: () => ['master', 'types'] as const,
  masterItemsScope: (tenantId: string) => ['master', tenantId, 'items'] as const,
  masterItemsTypeScope: (tenantId: string, typeCode: string) =>
    ['master', tenantId, 'items', typeCode] as const,
  masterItems: (tenantId: string, typeCode: string, active?: boolean) =>
    ['master', tenantId, 'items', typeCode, { active: active ?? null }] as const,
  followUpsScope: (tenantId: string) => ['follow-ups', tenantId] as const,
  followUpsQueue: (tenantId: string, filters: FollowUpsQueryFilters) =>
    ['follow-ups', tenantId, 'queue', filters] as const,
} as const;
