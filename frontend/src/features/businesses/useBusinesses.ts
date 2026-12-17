import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useAuth } from '@/features/auth/useAuth';
import {
  activateBusiness,
  createBusiness,
  deactivateBusiness,
  deleteBusiness,
  fetchBusinesses,
  fetchBusiness,
  fetchBusinessSummary,
  updateBusiness,
  type BusinessResponseDTO,
  type BusinessSummaryResponseDTO,
  type CreateBusinessRequestDTO,
  type PageResponseDTOBusinessResponseDTO,
  type UpdateBusinessRequestDTO,
} from '@/features/businesses/businesses-api';
import { ApiProblemError } from '@/lib/problem';
import { queryKeys, type BusinessesQueryFilters } from '@/lib/query-keys';

const BUSINESSES_STALE_TIME_MS = 15_000;

/**
 * Queries one page of CRM businesses scoped to the active tenant (GET /api/v1/businesses).
 */
export function useBusinessesQuery(filters: BusinessesQueryFilters, enabled = true) {
  const { status, tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const isReady = status === 'authenticated' && tenant !== null && enabled;

  return useQuery<PageResponseDTOBusinessResponseDTO>({
    queryKey: queryKeys.businessesList(tenantId, filters),
    queryFn: () =>
      fetchBusinesses({
        q: filters.searchText?.trim() || undefined,
        active: filters.active,
        page: filters.page,
        size: filters.size,
        sortBy: filters.sortBy,
        sortDirection: filters.sortDirection,
      }),
    enabled: isReady,
    staleTime: BUSINESSES_STALE_TIME_MS,
  });
}

/**
 * Queries one CRM business by id scoped to the active tenant (GET /api/v1/businesses/{businessId}).
 */
export function useBusinessDetailQuery(businessId: string) {
  const { status, tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const isReady = status === 'authenticated' && tenant !== null && Boolean(businessId);

  return useQuery<BusinessResponseDTO>({
    queryKey: queryKeys.businessDetail(tenantId, businessId),
    queryFn: () => fetchBusiness(businessId),
    enabled: isReady,
    staleTime: BUSINESSES_STALE_TIME_MS,
  });
}

/**
 * Queries summary counts (contactCount) for one CRM business scoped to the active tenant.
 */
export function useBusinessSummaryQuery(businessId: string) {
  const { status, tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const isReady = status === 'authenticated' && tenant !== null && Boolean(businessId);

  return useQuery<BusinessSummaryResponseDTO>({
    queryKey: queryKeys.businessSummary(tenantId, businessId),
    queryFn: () => fetchBusinessSummary(businessId),
    enabled: isReady,
    staleTime: BUSINESSES_STALE_TIME_MS,
  });
}

/**
 * Mutations for creating, updating, activating, deactivating, and deleting CRM businesses.
 * Refetches business queries on success and on 409 BUSINESS_VERSION_CONFLICT.
 */
export function useBusinessMutations() {
  const queryClient = useQueryClient();
  const { tenant } = useAuth();
  const tenantId = tenant?.id ?? '';

  async function invalidateBusinesses(
    businessId?: string,
    options: { includeContactLists?: boolean } = {},
  ): Promise<void> {
    if (!tenantId) {
      return;
    }
    const invalidations: Promise<void>[] = [
      queryClient.invalidateQueries({ queryKey: queryKeys.businessesScope(tenantId) }),
    ];
    if (businessId) {
      invalidations.push(
        queryClient.invalidateQueries({
          queryKey: queryKeys.businessDetail(tenantId, businessId),
        }),
        queryClient.invalidateQueries({
          queryKey: queryKeys.businessSummary(tenantId, businessId),
        }),
      );
    }
    if (options.includeContactLists) {
      invalidations.push(
        queryClient.invalidateQueries({ queryKey: queryKeys.contactsListScope(tenantId) }),
      );
    }
    await Promise.all(invalidations);
  }

  const create = useMutation({
    mutationFn: (payload: CreateBusinessRequestDTO) => createBusiness(payload),
    onSuccess: () => invalidateBusinesses(),
  });

  const update = useMutation({
    mutationFn: (input: { businessId: string; payload: UpdateBusinessRequestDTO }) =>
      updateBusiness(input.businessId, input.payload),
    onSuccess: (_data, variables) =>
      invalidateBusinesses(variables.businessId, { includeContactLists: true }),
    onError: async (error, variables) => {
      if (error instanceof ApiProblemError && error.code === 'BUSINESS_VERSION_CONFLICT') {
        await invalidateBusinesses(variables.businessId, { includeContactLists: true });
      }
    },
  });

  const deactivate = useMutation({
    mutationFn: (businessId: string) => deactivateBusiness(businessId),
    onSuccess: (_data, businessId) => invalidateBusinesses(businessId),
  });

  const activate = useMutation({
    mutationFn: (businessId: string) => activateBusiness(businessId),
    onSuccess: (_data, businessId) => invalidateBusinesses(businessId),
  });

  const remove = useMutation({
    mutationFn: (businessId: string) => deleteBusiness(businessId),
    onSuccess: async (_data, businessId) => {
      if (tenantId) {
        queryClient.removeQueries({ queryKey: queryKeys.businessDetail(tenantId, businessId) });
      }
      await invalidateBusinesses();
    },
  });

  return { create, update, deactivate, activate, remove };
}
