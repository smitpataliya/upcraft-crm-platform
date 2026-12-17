import { z } from 'zod';
import { apiClient, unwrapJsonResponse } from '@/lib/api/client';
import type { components, operations } from '@/lib/api/schema.generated';

/**
 * Generated OpenAPI DTO types for CRM inquiries.
 */
export type InquiryResponseDTO = components['schemas']['InquiryResponseDTO'];
export type InquirySummaryResponseDTO = components['schemas']['InquirySummaryResponseDTO'];
export type InquiryStatusCountResponseDTO = components['schemas']['InquiryStatusCountResponseDTO'];
export type InquiryCategoryCountResponseDTO =
  components['schemas']['InquiryCategoryCountResponseDTO'];
export type PageResponseDTOInquiryResponseDTO =
  components['schemas']['PageResponseDTOInquiryResponseDTO'];
export type CreateInquiryRequestDTO = components['schemas']['CreateInquiryRequestDTO'];
export type UpdateInquiryRequestDTO = components['schemas']['UpdateInquiryRequestDTO'];
export type ChangeInquiryStatusRequestDTO = components['schemas']['ChangeInquiryStatusRequestDTO'];
export type CloseInquiryRequestDTO = components['schemas']['CloseInquiryRequestDTO'];
export type CreateAssignmentRequestDTO = components['schemas']['CreateAssignmentRequestDTO'];
export type ListInquiriesQuery = NonNullable<operations['listInquiries']['parameters']['query']>;

const inquiryItemSummarySchema = z.object({
  id: z.string().uuid(),
  code: z.string(),
  label: z.string(),
});

const inquiryStatusSummarySchema = z.object({
  id: z.string().uuid(),
  code: z.string(),
  label: z.string(),
  category: z.string().nullable().optional(),
});

const inquiryResponseSchema = z.object({
  id: z.string().uuid(),
  number: z.string(),
  source: z.enum(['MANUAL', 'WEBSITE_API', 'IMPORT']),
  requesterName: z.string(),
  requesterEmail: z.string(),
  requesterPhone: z.string().nullable().optional(),
  companyName: z.string().nullable().optional(),
  businessId: z.string().uuid().nullable().optional(),
  businessName: z.string().nullable().optional(),
  queryType: inquiryItemSummarySchema,
  status: inquiryStatusSummarySchema,
  subject: z.string(),
  message: z.string(),
  closedAt: z.string().nullable().optional(),
  closedByUserId: z.string().uuid().nullable().optional(),
  closedReason: z.string().nullable().optional(),
  createdAt: z.string(),
  updatedAt: z.string(),
  version: z.number(),
});

const inquiryPageSchema = z.object({
  content: z.array(inquiryResponseSchema),
  totalElements: z.number(),
  totalPages: z.number(),
  currentPage: z.number(),
  pageSize: z.number(),
});

const inquiryStatusCountSchema = z.object({
  statusItemId: z.string().uuid(),
  code: z.string(),
  label: z.string(),
  category: z.string().nullable().optional(),
  inquiryCount: z.number(),
});

const inquiryCategoryCountSchema = z.object({
  category: z.string(),
  inquiryCount: z.number(),
});

const inquirySummarySchema = z.object({
  totalCount: z.number(),
  statusCounts: z.array(inquiryStatusCountSchema),
  categoryCounts: z.array(inquiryCategoryCountSchema),
});

/**
 * Fetches one page of CRM inquiries from GET /api/v1/inquiries and validates the response with Zod.
 */
export async function fetchInquiries(
  query: ListInquiriesQuery,
): Promise<PageResponseDTOInquiryResponseDTO> {
  const result = await apiClient.GET('/api/v1/inquiries', {
    params: { query },
  });
  return inquiryPageSchema.parse(unwrapJsonResponse(result));
}

/**
 * Fetches inquiry category and status summary counts from GET /api/v1/inquiries/summary.
 */
export async function fetchInquirySummary(): Promise<InquirySummaryResponseDTO> {
  const result = await apiClient.GET('/api/v1/inquiries/summary');
  return inquirySummarySchema.parse(unwrapJsonResponse(result));
}

/**
 * Fetches one CRM inquiry detail record from GET /api/v1/inquiries/{inquiryId}.
 */
export async function fetchInquiry(inquiryId: string): Promise<InquiryResponseDTO> {
  const result = await apiClient.GET('/api/v1/inquiries/{inquiryId}', {
    params: { path: { inquiryId } },
  });
  return inquiryResponseSchema.parse(unwrapJsonResponse(result));
}

/**
 * Creates a CRM inquiry via POST /api/v1/inquiries.
 */
export async function createInquiry(payload: CreateInquiryRequestDTO): Promise<InquiryResponseDTO> {
  const result = await apiClient.POST('/api/v1/inquiries', {
    body: payload,
  });
  return inquiryResponseSchema.parse(unwrapJsonResponse(result));
}

/**
 * Updates editable inquiry fields (businessId, queryTypeItemId, companyName) via PATCH /api/v1/inquiries/{inquiryId}.
 */
export async function updateInquiry(
  inquiryId: string,
  payload: UpdateInquiryRequestDTO,
): Promise<InquiryResponseDTO> {
  const result = await apiClient.PATCH('/api/v1/inquiries/{inquiryId}', {
    params: { path: { inquiryId } },
    body: payload,
  });
  return inquiryResponseSchema.parse(unwrapJsonResponse(result));
}

/**
 * Changes an inquiry's status via POST /api/v1/inquiries/{inquiryId}/status.
 */
export async function changeInquiryStatus(
  inquiryId: string,
  payload: ChangeInquiryStatusRequestDTO,
): Promise<InquiryResponseDTO> {
  const result = await apiClient.POST('/api/v1/inquiries/{inquiryId}/status', {
    params: { path: { inquiryId } },
    body: payload,
  });
  return inquiryResponseSchema.parse(unwrapJsonResponse(result));
}

/**
 * Assigns a team member to an inquiry via POST /api/v1/inquiries/{inquiryId}/assign.
 */
export async function assignInquiry(
  inquiryId: string,
  payload: CreateAssignmentRequestDTO,
): Promise<InquiryResponseDTO> {
  const result = await apiClient.POST('/api/v1/inquiries/{inquiryId}/assign', {
    params: { path: { inquiryId } },
    body: payload,
  });
  return inquiryResponseSchema.parse(unwrapJsonResponse(result));
}

/**
 * Closes an inquiry with a required reason via POST /api/v1/inquiries/{inquiryId}/close.
 */
export async function closeInquiry(
  inquiryId: string,
  payload: CloseInquiryRequestDTO,
): Promise<InquiryResponseDTO> {
  const result = await apiClient.POST('/api/v1/inquiries/{inquiryId}/close', {
    params: { path: { inquiryId } },
    body: payload,
  });
  return inquiryResponseSchema.parse(unwrapJsonResponse(result));
}
