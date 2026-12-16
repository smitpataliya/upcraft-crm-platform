import { useQuery } from '@tanstack/react-query';
import {
  fetchAccessPages,
  fetchCurrentUser,
  fetchMyAccess,
  type AccessPageResponseDTO,
  type MeResponseDTO,
  type MyAccessResponseDTO,
} from '@/features/access/access-api';
import { useAuth } from '@/features/auth/useAuth';
import { queryKeys } from '@/lib/query-keys';

const ACCESS_STALE_TIME_MS = 15_000;
const PAGES_STALE_TIME_MS = 5 * 60_000;
const ME_STALE_TIME_MS = 60_000;

/**
 * Queries the current signed-in user profile (GET /api/v1/me).
 */
export function useCurrentUserQuery() {
  const { status } = useAuth();
  const isReady = status === 'authenticated' || status === 'tenant_selection_required';

  return useQuery<MeResponseDTO>({
    queryKey: queryKeys.me(),
    queryFn: fetchCurrentUser,
    enabled: isReady,
    staleTime: ME_STALE_TIME_MS,
  });
}

/**
 * Queries the caller's effective page-access matrix for the active business (GET /api/v1/me/access).
 */
export function useMyAccessQuery() {
  const { status, tenant } = useAuth();
  const isAuthenticatedWithTenant = status === 'authenticated' && tenant !== null;

  return useQuery<MyAccessResponseDTO>({
    queryKey: queryKeys.myAccess(),
    queryFn: fetchMyAccess,
    enabled: isAuthenticatedWithTenant,
    staleTime: ACCESS_STALE_TIME_MS,
  });
}

/**
 * Queries the global 27-page registry with groups and adminOnly metadata (GET /api/v1/pages).
 */
export function usePagesQuery() {
  const { status, tenant } = useAuth();
  const isAuthenticatedWithTenant = status === 'authenticated' && tenant !== null;

  return useQuery<AccessPageResponseDTO[]>({
    queryKey: queryKeys.pages(),
    queryFn: fetchAccessPages,
    enabled: isAuthenticatedWithTenant,
    staleTime: PAGES_STALE_TIME_MS,
  });
}

/**
 * Result returned by useAccess(pageCode).
 */
export interface PageAccessResult {
  canRead: boolean;
  canWrite: boolean;
  isLoading: boolean;
  isError: boolean;
  error: unknown;
  isSystemAdmin: boolean;
  retry: () => void;
}

/**
 * Returns read and write rights for a given pageCode from GET /api/v1/me/access.
 * Fails closed (false/false) while loading, on error, or when a page code is absent.
 */
export function useAccess(pageCode: string): PageAccessResult {
  const accessQuery = useMyAccessQuery();
  const permission = accessQuery.data?.pages[pageCode];
  const canWrite = permission?.write ?? false;
  const canRead = (permission?.read ?? false) || canWrite;

  return {
    canRead,
    canWrite,
    isLoading: accessQuery.isLoading,
    isError: accessQuery.isError,
    error: accessQuery.error,
    isSystemAdmin: accessQuery.data?.role.system ?? false,
    retry: () => {
      void accessQuery.refetch();
    },
  };
}
