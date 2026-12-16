/**
 * Centralized TanStack Query keys for the application.
 * Keys never include access tokens, invitation tokens, passwords, or email addresses.
 */
export const queryKeys = {
  me: () => ['me'] as const,
  myAccess: () => ['me', 'access'] as const,
  pages: () => ['pages'] as const,
  members: () => ['members'] as const,
  roles: () => ['roles'] as const,
  roleDetail: (roleId: string) => ['roles', roleId] as const,
} as const;
