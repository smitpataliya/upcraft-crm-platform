import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useAuth } from '@/features/auth/useAuth';
import {
  assignInquiry,
  changeInquiryStatus,
  closeInquiry,
  createInquiry,
  fetchInquiries,
  fetchInquiry,
  fetchInquirySummary,
  updateInquiry,
  type ChangeInquiryStatusRequestDTO,
  type CloseInquiryRequestDTO,
  type CreateAssignmentRequestDTO,
  type CreateInquiryRequestDTO,
  type InquiryResponseDTO,
  type InquirySummaryResponseDTO,
  type PageResponseDTOInquiryResponseDTO,
  type UpdateInquiryRequestDTO,
} from '@/features/inquiries/inquiries-api';
import {
  DEFAULT_INQUIRY_SORT_BY,
  DEFAULT_INQUIRY_SORT_DIRECTION,
  INQUIRY_LIST_STALE_TIME_MS,
  toBoundaryInstant,
} from '@/features/inquiries/inquiry-constants';
import { fetchMembers, type MemberResponseDTO } from '@/features/users/users-api';
import { queryKeys, type InquiriesQueryFilters } from '@/lib/query-keys';

/**
 * Queries one page of CRM inquiries scoped to the active tenant (GET /api/v1/inquiries).
 */
export function useInquiriesListQuery(filters: InquiriesQueryFilters, enabled = true) {
  const { status, tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const isReady = status === 'authenticated' && tenant !== null && enabled;
  const isDefaultSort =
    filters.sortBy === DEFAULT_INQUIRY_SORT_BY &&
    filters.sortDirection === DEFAULT_INQUIRY_SORT_DIRECTION;

  return useQuery<PageResponseDTOInquiryResponseDTO>({
    queryKey: queryKeys.inquiriesList(tenantId, filters),
    queryFn: () =>
      fetchInquiries({
        status: filters.status || undefined,
        category: filters.category || undefined,
        q: filters.q?.trim() || undefined,
        assigneeId: filters.assigneeId || undefined,
        from: toBoundaryInstant(filters.from, 'start'),
        to: toBoundaryInstant(filters.to, 'end'),
        page: filters.page,
        size: filters.size,
        sortBy: isDefaultSort ? undefined : filters.sortBy,
        sortDirection: isDefaultSort ? undefined : filters.sortDirection,
      }),
    enabled: isReady,
    staleTime: INQUIRY_LIST_STALE_TIME_MS,
  });
}

/**
 * Queries inquiry category and status counts for the active tenant (GET /api/v1/inquiries/summary).
 */
export function useInquirySummaryQuery(enabled = true) {
  const { status, tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const isReady = status === 'authenticated' && tenant !== null && enabled;

  return useQuery<InquirySummaryResponseDTO>({
    queryKey: queryKeys.inquiriesSummary(tenantId),
    queryFn: fetchInquirySummary,
    enabled: isReady,
    staleTime: INQUIRY_LIST_STALE_TIME_MS,
  });
}

/**
 * Queries one inquiry record scoped to the active tenant (GET /api/v1/inquiries/{inquiryId}).
 */
export function useInquiryDetailQuery(inquiryId: string) {
  const { status, tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const isReady = status === 'authenticated' && tenant !== null && Boolean(inquiryId);

  return useQuery<InquiryResponseDTO>({
    queryKey: queryKeys.inquiryDetail(tenantId, inquiryId),
    queryFn: () => fetchInquiry(inquiryId),
    enabled: isReady,
    staleTime: INQUIRY_LIST_STALE_TIME_MS,
  });
}

/**
 * Conditionally loads team members for inquiry assignment/filtering only when USERS read is granted.
 */
export function useInquiryAssigneeMembersQuery(canReadUsers: boolean) {
  const { status, tenant } = useAuth();
  const isReady = status === 'authenticated' && tenant !== null && canReadUsers;

  return useQuery<MemberResponseDTO[]>({
    queryKey: queryKeys.members(),
    queryFn: fetchMembers,
    enabled: isReady,
    staleTime: INQUIRY_LIST_STALE_TIME_MS,
  });
}

/**
 * Mutations for creating, editing, changing status, assigning, and closing inquiries.
 * Keeps list, summary, and detail caches synchronized with the server response.
 */
export function useInquiryMutations() {
  const queryClient = useQueryClient();
  const { tenant } = useAuth();
  const tenantId = tenant?.id ?? '';

  async function syncInquiryCaches(updatedInquiry: InquiryResponseDTO): Promise<void> {
    if (!tenantId) {
      return;
    }
    queryClient.setQueryData(queryKeys.inquiryDetail(tenantId, updatedInquiry.id), updatedInquiry);
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: queryKeys.inquiriesListScope(tenantId) }),
      queryClient.invalidateQueries({ queryKey: queryKeys.inquiriesSummary(tenantId) }),
    ]);
  }

  const create = useMutation({
    mutationFn: (payload: CreateInquiryRequestDTO) => createInquiry(payload),
    onSuccess: syncInquiryCaches,
  });

  const update = useMutation({
    mutationFn: (input: { inquiryId: string; payload: UpdateInquiryRequestDTO }) =>
      updateInquiry(input.inquiryId, input.payload),
    onSuccess: async (updatedInquiry) => {
      await syncInquiryCaches(updatedInquiry);
      if (tenantId) {
        await queryClient.invalidateQueries({
          queryKey: queryKeys.engagementParentScope(
            tenantId,
            `/api/v1/inquiries/${updatedInquiry.id}`,
          ),
        });
      }
    },
  });

  const changeStatus = useMutation({
    mutationFn: (input: { inquiryId: string; payload: ChangeInquiryStatusRequestDTO }) =>
      changeInquiryStatus(input.inquiryId, input.payload),
    onSuccess: async (updatedInquiry) => {
      await syncInquiryCaches(updatedInquiry);
      if (tenantId) {
        await queryClient.invalidateQueries({
          queryKey: queryKeys.engagementParentScope(
            tenantId,
            `/api/v1/inquiries/${updatedInquiry.id}`,
          ),
        });
      }
    },
  });

  const assign = useMutation({
    mutationFn: (input: { inquiryId: string; payload: CreateAssignmentRequestDTO }) =>
      assignInquiry(input.inquiryId, input.payload),
    onSuccess: async (updatedInquiry) => {
      await syncInquiryCaches(updatedInquiry);
      if (tenantId) {
        await queryClient.invalidateQueries({
          queryKey: queryKeys.engagementParentScope(
            tenantId,
            `/api/v1/inquiries/${updatedInquiry.id}`,
          ),
        });
      }
    },
  });

  const close = useMutation({
    mutationFn: (input: { inquiryId: string; payload: CloseInquiryRequestDTO }) =>
      closeInquiry(input.inquiryId, input.payload),
    onSuccess: async (updatedInquiry) => {
      await syncInquiryCaches(updatedInquiry);
      if (tenantId) {
        await queryClient.invalidateQueries({
          queryKey: queryKeys.engagementParentScope(
            tenantId,
            `/api/v1/inquiries/${updatedInquiry.id}`,
          ),
        });
      }
    },
  });

  return { create, update, changeStatus, assign, close };
}
