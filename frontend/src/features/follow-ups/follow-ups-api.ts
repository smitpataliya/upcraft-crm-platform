import { z } from 'zod';
import type { ApiFollowUpBucket } from '@/features/follow-ups/follow-up-constants';
import { apiClient, unwrapJsonResponse } from '@/lib/api/client';
import type { components, operations } from '@/lib/api/schema.generated';

/**
 * Generated OpenAPI DTO types for the follow-up queue endpoint.
 */
export type GeneratedFollowUpResponseDTO = components['schemas']['FollowUpResponseDTO'];
export type MasterItemSummaryDTO = components['schemas']['MasterItemSummaryDTO'];
export type ContactSummaryDTO = components['schemas']['ContactSummaryDTO'];
export type ReadFollowUpQueueQuery = NonNullable<operations['readQueue']['parameters']['query']>;

/**
 * Runtime-safe follow-up queue item model tolerant of nullable optional completion/description fields.
 */
export interface FollowUpItem extends Omit<
  GeneratedFollowUpResponseDTO,
  | 'description'
  | 'outcome'
  | 'completedAt'
  | 'completedByUserId'
  | 'completionNote'
  | 'previousFollowUpId'
> {
  description?: string | null;
  outcome?: MasterItemSummaryDTO | null;
  completedAt?: string | null;
  completedByUserId?: string | null;
  completionNote?: string | null;
  previousFollowUpId?: string | null;
}

/**
 * Paged follow-up queue response returned by GET /api/v1/follow-ups.
 */
export interface FollowUpQueuePageResponse {
  content: FollowUpItem[];
  totalElements: number;
  totalPages: number;
  currentPage: number;
  pageSize: number;
}

/**
 * Filter parameters for querying the follow-up queue.
 */
export interface FollowUpQueueFilters {
  bucket?: ApiFollowUpBucket;
  assigneeId?: string;
  page: number;
  size: number;
}

const masterItemSummarySchema = z.object({
  id: z.string().uuid(),
  code: z.string(),
  label: z.string(),
  active: z.boolean(),
});

const contactSummarySchema = z.object({
  id: z.string().uuid(),
  fullName: z.string(),
});

const followUpItemSchema = z.object({
  id: z.string().uuid(),
  parentType: z.string(),
  parentId: z.string().uuid(),
  subject: z.string(),
  description: z.string().nullable().optional(),
  mode: masterItemSummarySchema,
  scheduledAt: z.string(),
  followUpStatus: z.enum(['SCHEDULED', 'COMPLETED', 'RESCHEDULED', 'CANCELLED']),
  overdue: z.boolean(),
  assigneeUserId: z.string().uuid(),
  outcome: masterItemSummarySchema.nullable().optional(),
  completedAt: z.string().nullable().optional(),
  completedByUserId: z.string().uuid().nullable().optional(),
  completionNote: z.string().nullable().optional(),
  previousFollowUpId: z.string().uuid().nullable().optional(),
  contacts: z.array(contactSummarySchema),
  version: z.number(),
  createdAt: z.string(),
});

const followUpQueuePageSchema = z.object({
  content: z.array(followUpItemSchema),
  totalElements: z.number(),
  totalPages: z.number(),
  currentPage: z.number(),
  pageSize: z.number(),
});

/**
 * Fetches one page of follow-up queue items from GET /api/v1/follow-ups and validates it with Zod.
 */
export async function fetchFollowUpQueue(
  filters: FollowUpQueueFilters,
): Promise<FollowUpQueuePageResponse> {
  const queryParams: ReadFollowUpQueueQuery = {
    page: filters.page,
    size: filters.size,
  };
  if (filters.bucket) {
    queryParams.bucket = filters.bucket;
  }
  if (filters.assigneeId) {
    queryParams.assigneeId = filters.assigneeId;
  }

  const result = await apiClient.GET('/api/v1/follow-ups', {
    params: { query: queryParams },
  });
  return followUpQueuePageSchema.parse(unwrapJsonResponse(result));
}
