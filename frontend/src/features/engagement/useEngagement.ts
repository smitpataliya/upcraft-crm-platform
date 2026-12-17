import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useAuth } from '@/features/auth/useAuth';
import {
  cancelEngagementFollowUp,
  completeEngagementFollowUp,
  createEngagementCommunication,
  createEngagementFollowUp,
  createEngagementNote,
  deleteEngagementAssignment,
  deleteEngagementCommunication,
  fetchEngagementAssignments,
  fetchEngagementCommunications,
  fetchEngagementFollowUps,
  fetchEngagementNotes,
  fetchEngagementTimeline,
  rescheduleEngagementFollowUp,
  updateEngagementCommunication,
  updateEngagementFollowUp,
  type AssignmentResponseDTO,
  type CancelFollowUpRequestDTO,
  type CompleteFollowUpRequestDTO,
  type CreateCommunicationRequestDTO,
  type CreateFollowUpRequestDTO,
  type CreateNoteRequestDTO,
  type EngagementCommunicationItem,
  type EngagementCommunicationPage,
  type EngagementFollowUpItem,
  type EngagementFollowUpPage,
  type NoteResponseDTO,
  type PageResponseDTONoteResponseDTO,
  type RescheduleFollowUpRequestDTO,
  type TimelinePageResponseDTO,
  type UpdateCommunicationRequestDTO,
  type UpdateFollowUpRequestDTO,
} from '@/features/engagement/engagement-api';
import {
  ENGAGEMENT_LIST_PAGE_SIZE,
  ENGAGEMENT_STALE_TIME_MS,
  ENGAGEMENT_TIMELINE_PAGE_SIZE,
  normalizeEngagementBasePath,
} from '@/features/engagement/engagement-constants';
import { ApiProblemError } from '@/lib/problem';
import { queryKeys } from '@/lib/query-keys';

interface EngagementMutationCallbacks {
  onParentClosed?: () => void | Promise<void>;
}

/**
 * Shared mutation error side-effects: triggers parent refetch when closed and refreshes master lists on deactivation.
 */
function handleEngagementProblem(
  error: unknown,
  queryClient: ReturnType<typeof useQueryClient>,
  tenantId: string,
  callbacks?: EngagementMutationCallbacks,
): void {
  if (!(error instanceof ApiProblemError)) {
    return;
  }
  if (error.code === 'ENGAGEMENT_PARENT_CLOSED' || error.code === 'INQUIRY_CLOSED') {
    void callbacks?.onParentClosed?.();
  }
  if (
    error.code === 'INQUIRY_MASTER_ITEM_INVALID' ||
    error.code === 'ENGAGEMENT_MASTER_ITEM_INVALID'
  ) {
    void queryClient.invalidateQueries({ queryKey: queryKeys.masterItemsScope(tenantId) });
  }
}

/**
 * Queries paginated notes for a CRM record sub-resource.
 */
export function useEngagementNotesQuery(
  basePath: string,
  page = 0,
  size = ENGAGEMENT_LIST_PAGE_SIZE,
  enabled = true,
) {
  const { status, tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const normalized = normalizeEngagementBasePath(basePath);
  const isReady = status === 'authenticated' && tenant !== null && Boolean(normalized) && enabled;

  return useQuery<PageResponseDTONoteResponseDTO>({
    queryKey: queryKeys.engagementNotes(tenantId, normalized, page, size),
    queryFn: () => fetchEngagementNotes(normalized, page, size),
    enabled: isReady,
    staleTime: ENGAGEMENT_STALE_TIME_MS,
  });
}

/**
 * Adds a new note to a CRM record and invalidates notes + timeline queries.
 */
export function useCreateEngagementNoteMutation(
  basePath: string,
  callbacks?: EngagementMutationCallbacks,
) {
  const queryClient = useQueryClient();
  const { tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const normalized = normalizeEngagementBasePath(basePath);

  return useMutation<NoteResponseDTO, Error, CreateNoteRequestDTO>({
    mutationFn: (body) => createEngagementNote(normalized, body),
    onSuccess: async () => {
      await Promise.all([
        queryClient.invalidateQueries({
          queryKey: queryKeys.engagementParentScope(tenantId, normalized),
        }),
      ]);
    },
    onError: (error) => handleEngagementProblem(error, queryClient, tenantId, callbacks),
  });
}

/**
 * Queries team member assignments on a CRM record.
 */
export function useEngagementAssignmentsQuery(basePath: string, enabled = true) {
  const { status, tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const normalized = normalizeEngagementBasePath(basePath);
  const isReady = status === 'authenticated' && tenant !== null && Boolean(normalized) && enabled;

  return useQuery<AssignmentResponseDTO[]>({
    queryKey: queryKeys.engagementAssignments(tenantId, normalized),
    queryFn: () => fetchEngagementAssignments(normalized),
    enabled: isReady,
    staleTime: ENGAGEMENT_STALE_TIME_MS,
  });
}

/**
 * Unassigns one team member from a CRM record and refreshes assignments + timeline.
 */
export function useDeleteEngagementAssignmentMutation(
  basePath: string,
  callbacks?: EngagementMutationCallbacks,
) {
  const queryClient = useQueryClient();
  const { tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const normalized = normalizeEngagementBasePath(basePath);

  return useMutation<void, Error, string>({
    mutationFn: (assignmentId) => deleteEngagementAssignment(normalized, assignmentId),
    onSuccess: async () => {
      await queryClient.invalidateQueries({
        queryKey: queryKeys.engagementParentScope(tenantId, normalized),
      });
    },
    onError: (error) => handleEngagementProblem(error, queryClient, tenantId, callbacks),
  });
}

/**
 * Queries paginated follow-ups for a CRM record.
 */
export function useEngagementFollowUpsQuery(
  basePath: string,
  page = 0,
  size = ENGAGEMENT_LIST_PAGE_SIZE,
  enabled = true,
) {
  const { status, tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const normalized = normalizeEngagementBasePath(basePath);
  const isReady = status === 'authenticated' && tenant !== null && Boolean(normalized) && enabled;

  return useQuery<EngagementFollowUpPage>({
    queryKey: queryKeys.engagementFollowUps(tenantId, normalized, page, size),
    queryFn: () => fetchEngagementFollowUps(normalized, page, size),
    enabled: isReady,
    staleTime: ENGAGEMENT_STALE_TIME_MS,
  });
}

/**
 * Schedules a new follow-up under a CRM record.
 */
export function useCreateEngagementFollowUpMutation(
  basePath: string,
  callbacks?: EngagementMutationCallbacks,
) {
  const queryClient = useQueryClient();
  const { tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const normalized = normalizeEngagementBasePath(basePath);

  return useMutation<EngagementFollowUpItem, Error, CreateFollowUpRequestDTO>({
    mutationFn: (body) => createEngagementFollowUp(normalized, body),
    onSuccess: async () => {
      await Promise.all([
        queryClient.invalidateQueries({
          queryKey: queryKeys.engagementParentScope(tenantId, normalized),
        }),
        queryClient.invalidateQueries({ queryKey: queryKeys.followUpsScope(tenantId) }),
      ]);
    },
    onError: (error) => handleEngagementProblem(error, queryClient, tenantId, callbacks),
  });
}

/**
 * Updates editable fields on an existing follow-up under a CRM record.
 */
export function useUpdateEngagementFollowUpMutation(
  basePath: string,
  callbacks?: EngagementMutationCallbacks,
) {
  const queryClient = useQueryClient();
  const { tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const normalized = normalizeEngagementBasePath(basePath);

  return useMutation<
    EngagementFollowUpItem,
    Error,
    { followUpId: string; body: UpdateFollowUpRequestDTO }
  >({
    mutationFn: ({ followUpId, body }) => updateEngagementFollowUp(normalized, followUpId, body),
    onSuccess: async () => {
      await Promise.all([
        queryClient.invalidateQueries({
          queryKey: queryKeys.engagementParentScope(tenantId, normalized),
        }),
        queryClient.invalidateQueries({ queryKey: queryKeys.followUpsScope(tenantId) }),
      ]);
    },
    onError: (error) => handleEngagementProblem(error, queryClient, tenantId, callbacks),
  });
}

/**
 * Marks a follow-up complete with an outcome item and optional note.
 */
export function useCompleteEngagementFollowUpMutation(
  basePath: string,
  callbacks?: EngagementMutationCallbacks,
) {
  const queryClient = useQueryClient();
  const { tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const normalized = normalizeEngagementBasePath(basePath);

  return useMutation<
    EngagementFollowUpItem,
    Error,
    { followUpId: string; body: CompleteFollowUpRequestDTO }
  >({
    mutationFn: ({ followUpId, body }) => completeEngagementFollowUp(normalized, followUpId, body),
    onSuccess: async () => {
      await Promise.all([
        queryClient.invalidateQueries({
          queryKey: queryKeys.engagementParentScope(tenantId, normalized),
        }),
        queryClient.invalidateQueries({ queryKey: queryKeys.followUpsScope(tenantId) }),
      ]);
    },
    onError: (error) => handleEngagementProblem(error, queryClient, tenantId, callbacks),
  });
}

/**
 * Reschedules a follow-up to a new UTC instant.
 */
export function useRescheduleEngagementFollowUpMutation(
  basePath: string,
  callbacks?: EngagementMutationCallbacks,
) {
  const queryClient = useQueryClient();
  const { tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const normalized = normalizeEngagementBasePath(basePath);

  return useMutation<
    EngagementFollowUpItem,
    Error,
    { followUpId: string; body: RescheduleFollowUpRequestDTO }
  >({
    mutationFn: ({ followUpId, body }) =>
      rescheduleEngagementFollowUp(normalized, followUpId, body),
    onSuccess: async () => {
      await Promise.all([
        queryClient.invalidateQueries({
          queryKey: queryKeys.engagementParentScope(tenantId, normalized),
        }),
        queryClient.invalidateQueries({ queryKey: queryKeys.followUpsScope(tenantId) }),
      ]);
    },
    onError: (error) => handleEngagementProblem(error, queryClient, tenantId, callbacks),
  });
}

/**
 * Cancels an open follow-up.
 */
export function useCancelEngagementFollowUpMutation(
  basePath: string,
  callbacks?: EngagementMutationCallbacks,
) {
  const queryClient = useQueryClient();
  const { tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const normalized = normalizeEngagementBasePath(basePath);

  return useMutation<
    EngagementFollowUpItem,
    Error,
    { followUpId: string; body: CancelFollowUpRequestDTO }
  >({
    mutationFn: ({ followUpId, body }) => cancelEngagementFollowUp(normalized, followUpId, body),
    onSuccess: async () => {
      await Promise.all([
        queryClient.invalidateQueries({
          queryKey: queryKeys.engagementParentScope(tenantId, normalized),
        }),
        queryClient.invalidateQueries({ queryKey: queryKeys.followUpsScope(tenantId) }),
      ]);
    },
    onError: (error) => handleEngagementProblem(error, queryClient, tenantId, callbacks),
  });
}

/**
 * Queries paginated communication logs for a CRM record.
 */
export function useEngagementCommunicationsQuery(
  basePath: string,
  page = 0,
  size = ENGAGEMENT_LIST_PAGE_SIZE,
  enabled = true,
) {
  const { status, tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const normalized = normalizeEngagementBasePath(basePath);
  const isReady = status === 'authenticated' && tenant !== null && Boolean(normalized) && enabled;

  return useQuery<EngagementCommunicationPage>({
    queryKey: queryKeys.engagementCommunications(tenantId, normalized, page, size),
    queryFn: () => fetchEngagementCommunications(normalized, page, size),
    enabled: isReady,
    staleTime: ENGAGEMENT_STALE_TIME_MS,
  });
}

/**
 * Logs a new communication entry on a CRM record.
 */
export function useCreateEngagementCommunicationMutation(
  basePath: string,
  callbacks?: EngagementMutationCallbacks,
) {
  const queryClient = useQueryClient();
  const { tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const normalized = normalizeEngagementBasePath(basePath);

  return useMutation<EngagementCommunicationItem, Error, CreateCommunicationRequestDTO>({
    mutationFn: (body) => createEngagementCommunication(normalized, body),
    onSuccess: async () => {
      await queryClient.invalidateQueries({
        queryKey: queryKeys.engagementParentScope(tenantId, normalized),
      });
    },
    onError: (error) => handleEngagementProblem(error, queryClient, tenantId, callbacks),
  });
}

/**
 * Updates an existing communication log entry on a CRM record.
 */
export function useUpdateEngagementCommunicationMutation(
  basePath: string,
  callbacks?: EngagementMutationCallbacks,
) {
  const queryClient = useQueryClient();
  const { tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const normalized = normalizeEngagementBasePath(basePath);

  return useMutation<
    EngagementCommunicationItem,
    Error,
    { communicationLogId: string; body: UpdateCommunicationRequestDTO }
  >({
    mutationFn: ({ communicationLogId, body }) =>
      updateEngagementCommunication(normalized, communicationLogId, body),
    onSuccess: async () => {
      await queryClient.invalidateQueries({
        queryKey: queryKeys.engagementParentScope(tenantId, normalized),
      });
    },
    onError: (error) => handleEngagementProblem(error, queryClient, tenantId, callbacks),
  });
}

/**
 * Deletes a communication log entry from a CRM record.
 */
export function useDeleteEngagementCommunicationMutation(
  basePath: string,
  callbacks?: EngagementMutationCallbacks,
) {
  const queryClient = useQueryClient();
  const { tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const normalized = normalizeEngagementBasePath(basePath);

  return useMutation<void, Error, string>({
    mutationFn: (communicationLogId) =>
      deleteEngagementCommunication(normalized, communicationLogId),
    onSuccess: async () => {
      await queryClient.invalidateQueries({
        queryKey: queryKeys.engagementParentScope(tenantId, normalized),
      });
    },
    onError: (error) => handleEngagementProblem(error, queryClient, tenantId, callbacks),
  });
}

/**
 * Cursor-paginated infinite query for the record's unified chronological timeline.
 */
export function useEngagementTimelineInfiniteQuery(
  basePath: string,
  size = ENGAGEMENT_TIMELINE_PAGE_SIZE,
  enabled = true,
) {
  const { status, tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const normalized = normalizeEngagementBasePath(basePath);
  const isReady = status === 'authenticated' && tenant !== null && Boolean(normalized) && enabled;

  return useInfiniteQuery<TimelinePageResponseDTO>({
    queryKey: queryKeys.engagementTimeline(tenantId, normalized),
    initialPageParam: undefined as string | undefined,
    queryFn: ({ pageParam }) =>
      fetchEngagementTimeline(normalized, pageParam as string | undefined, size),
    getNextPageParam: (lastPage) => lastPage.nextCursor ?? undefined,
    enabled: isReady,
    staleTime: ENGAGEMENT_STALE_TIME_MS,
  });
}
