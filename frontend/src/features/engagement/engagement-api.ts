import { z } from 'zod';
import { defaultAuthCoordinator } from '@/features/auth/auth-session';
import { normalizeEngagementBasePath } from '@/features/engagement/engagement-constants';
import type { components } from '@/lib/api/schema.generated';
import { parseProblemResponse } from '@/lib/problem';

export type CreateNoteRequestDTO = components['schemas']['CreateNoteRequestDTO'];
export type NoteResponseDTO = components['schemas']['NoteResponseDTO'];
export type PageResponseDTONoteResponseDTO =
  components['schemas']['PageResponseDTONoteResponseDTO'];
export type AssignmentResponseDTO = components['schemas']['AssignmentResponseDTO'];
export type CreateFollowUpRequestDTO = components['schemas']['CreateFollowUpRequestDTO'];
export type UpdateFollowUpRequestDTO = components['schemas']['UpdateFollowUpRequestDTO'];
export type CompleteFollowUpRequestDTO = components['schemas']['CompleteFollowUpRequestDTO'];
export type RescheduleFollowUpRequestDTO = components['schemas']['RescheduleFollowUpRequestDTO'];
export type CancelFollowUpRequestDTO = components['schemas']['CancelFollowUpRequestDTO'];
export type CreateCommunicationRequestDTO = components['schemas']['CreateCommunicationRequestDTO'];
export type UpdateCommunicationRequestDTO = components['schemas']['UpdateCommunicationRequestDTO'];
export type TimelineEventResponseDTO = components['schemas']['TimelineEventResponseDTO'];
export type TimelinePageResponseDTO = components['schemas']['TimelinePageResponseDTO'];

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

const noteSchema = z.object({
  id: z.string().uuid(),
  body: z.string(),
  createdBy: z.string(),
  createdAt: z.string(),
});

const notePageSchema = z.object({
  content: z.array(noteSchema),
  totalElements: z.number(),
  totalPages: z.number(),
  currentPage: z.number(),
  pageSize: z.number(),
});

const assignmentSchema = z.object({
  id: z.string().uuid(),
  assigneeUserId: z.string().uuid(),
  createdBy: z.string(),
  createdAt: z.string(),
});

const followUpSchema = z.object({
  id: z.string().uuid(),
  parentType: z.string(),
  parentId: z.string().uuid(),
  subject: z.string(),
  description: z.string().nullable().optional(),
  mode: masterItemSummarySchema,
  scheduledAt: z.string(),
  followUpStatus: z.enum(['SCHEDULED', 'COMPLETED', 'RESCHEDULED', 'CANCELLED']),
  overdue: z.boolean(),
  assigneeUserId: z.string().uuid().nullable().optional(),
  outcome: masterItemSummarySchema.nullable().optional(),
  completedAt: z.string().nullable().optional(),
  completedByUserId: z.string().uuid().nullable().optional(),
  completionNote: z.string().nullable().optional(),
  previousFollowUpId: z.string().uuid().nullable().optional(),
  contacts: z.array(contactSummarySchema).default([]),
  version: z.number(),
  createdAt: z.string(),
});

/**
 * Runtime follow-up item type permitting nullable backend fields before completion.
 */
export type EngagementFollowUpItem = z.infer<typeof followUpSchema>;

const followUpPageSchema = z.object({
  content: z.array(followUpSchema),
  totalElements: z.number(),
  totalPages: z.number(),
  currentPage: z.number(),
  pageSize: z.number(),
});

/**
 * Paginated response type for engagement follow-ups.
 */
export type EngagementFollowUpPage = z.infer<typeof followUpPageSchema>;

const communicationSchema = z.object({
  id: z.string().uuid(),
  parentType: z.string(),
  parentId: z.string().uuid(),
  type: masterItemSummarySchema,
  direction: z.enum(['INBOUND', 'OUTBOUND']),
  subject: z.string(),
  agenda: z.string().nullable().optional(),
  startedAt: z.string(),
  durationMinutes: z.number().nullable().optional(),
  outcome: masterItemSummarySchema.nullable().optional(),
  comment: z.string().nullable().optional(),
  loggedByUserId: z.string().uuid(),
  followUpId: z.string().uuid().nullable().optional(),
  contacts: z.array(contactSummarySchema).default([]),
  version: z.number(),
  createdAt: z.string(),
});

/**
 * Runtime communication item type permitting nullable optional backend fields.
 */
export type EngagementCommunicationItem = z.infer<typeof communicationSchema>;

const communicationPageSchema = z.object({
  content: z.array(communicationSchema),
  totalElements: z.number(),
  totalPages: z.number(),
  currentPage: z.number(),
  pageSize: z.number(),
});

/**
 * Paginated response type for engagement communications.
 */
export type EngagementCommunicationPage = z.infer<typeof communicationPageSchema>;

const timelineEventSchema = z.object({
  id: z.string().uuid(),
  eventType: z.string(),
  summary: z.string(),
  referenceId: z.string().uuid().nullable().optional(),
  actorUserId: z.string().uuid().nullable().optional(),
  occurredAt: z.string(),
});

const timelinePageSchema = z.object({
  content: z.array(timelineEventSchema),
  nextCursor: z.string().nullable().optional(),
  pageSize: z.number(),
});

/**
 * Sends a JSON or void request against a record engagement sub-resource using authenticated fetch.
 */
async function requestEngagementJson<T>(
  url: string,
  options: { method?: 'GET' | 'POST' | 'PATCH' | 'DELETE'; body?: unknown },
  schema: z.ZodType<T>,
): Promise<T> {
  const headers = new Headers();
  headers.set('Accept', 'application/json');
  let serializedBody: string | undefined;
  if (options.body !== undefined) {
    headers.set('Content-Type', 'application/json');
    serializedBody = JSON.stringify(options.body);
  }
  const response = await defaultAuthCoordinator.authenticatedFetch(url, {
    method: options.method ?? 'GET',
    headers,
    body: serializedBody,
  });
  if (!response.ok) {
    const errorText = await response.text();
    let parsedErrorBody: unknown = undefined;
    if (errorText) {
      try {
        parsedErrorBody = JSON.parse(errorText) as unknown;
      } catch {
        parsedErrorBody = undefined;
      }
    }
    throw parseProblemResponse(response, parsedErrorBody);
  }
  const rawBody = await response.text();
  const parsed = rawBody ? (JSON.parse(rawBody) as unknown) : {};
  return schema.parse(parsed);
}

/**
 * Sends a void-returning mutation against a record engagement sub-resource.
 */
async function requestEngagementVoid(url: string, method: 'DELETE' | 'POST'): Promise<void> {
  const response = await defaultAuthCoordinator.authenticatedFetch(url, {
    method,
    headers: { Accept: 'application/json' },
  });
  if (!response.ok) {
    const errorText = await response.text();
    let parsedErrorBody: unknown = undefined;
    if (errorText) {
      try {
        parsedErrorBody = JSON.parse(errorText) as unknown;
      } catch {
        parsedErrorBody = undefined;
      }
    }
    throw parseProblemResponse(response, parsedErrorBody);
  }
}

/**
 * Fetches paginated notes for a CRM parent record.
 */
export async function fetchEngagementNotes(
  basePath: string,
  page: number,
  size: number,
): Promise<PageResponseDTONoteResponseDTO> {
  const apiBase = normalizeEngagementBasePath(basePath);
  const query = new URLSearchParams({ page: String(page), size: String(size) });
  return requestEngagementJson(
    `${apiBase}/notes?${query.toString()}`,
    { method: 'GET' },
    notePageSchema,
  );
}

/**
 * Adds a new note to a CRM parent record.
 */
export async function createEngagementNote(
  basePath: string,
  body: CreateNoteRequestDTO,
): Promise<NoteResponseDTO> {
  const apiBase = normalizeEngagementBasePath(basePath);
  return requestEngagementJson(`${apiBase}/notes`, { method: 'POST', body }, noteSchema);
}

/**
 * Lists team member assignments for a CRM parent record.
 */
export async function fetchEngagementAssignments(
  basePath: string,
): Promise<AssignmentResponseDTO[]> {
  const apiBase = normalizeEngagementBasePath(basePath);
  return requestEngagementJson(
    `${apiBase}/assignments`,
    { method: 'GET' },
    z.array(assignmentSchema),
  );
}

/**
 * Removes an assignment from a CRM parent record.
 */
export async function deleteEngagementAssignment(
  basePath: string,
  assignmentId: string,
): Promise<void> {
  const apiBase = normalizeEngagementBasePath(basePath);
  return requestEngagementVoid(`${apiBase}/assignments/${assignmentId}`, 'DELETE');
}

/**
 * Fetches paginated follow-ups for a CRM parent record.
 */
export async function fetchEngagementFollowUps(
  basePath: string,
  page: number,
  size: number,
): Promise<EngagementFollowUpPage> {
  const apiBase = normalizeEngagementBasePath(basePath);
  const query = new URLSearchParams({ page: String(page), size: String(size) });
  return requestEngagementJson(
    `${apiBase}/follow-ups?${query.toString()}`,
    { method: 'GET' },
    followUpPageSchema,
  );
}

/**
 * Schedules a new follow-up on a CRM parent record.
 */
export async function createEngagementFollowUp(
  basePath: string,
  body: CreateFollowUpRequestDTO,
): Promise<EngagementFollowUpItem> {
  const apiBase = normalizeEngagementBasePath(basePath);
  return requestEngagementJson(`${apiBase}/follow-ups`, { method: 'POST', body }, followUpSchema);
}

/**
 * Updates editable fields on an existing scheduled follow-up.
 */
export async function updateEngagementFollowUp(
  basePath: string,
  followUpId: string,
  body: UpdateFollowUpRequestDTO,
): Promise<EngagementFollowUpItem> {
  const apiBase = normalizeEngagementBasePath(basePath);
  return requestEngagementJson(
    `${apiBase}/follow-ups/${followUpId}`,
    { method: 'PATCH', body },
    followUpSchema,
  );
}

/**
 * Marks a follow-up completed with outcome and optional completion note.
 */
export async function completeEngagementFollowUp(
  basePath: string,
  followUpId: string,
  body: CompleteFollowUpRequestDTO,
): Promise<EngagementFollowUpItem> {
  const apiBase = normalizeEngagementBasePath(basePath);
  return requestEngagementJson(
    `${apiBase}/follow-ups/${followUpId}/complete`,
    { method: 'POST', body },
    followUpSchema,
  );
}

/**
 * Reschedules a follow-up to a new date/time.
 */
export async function rescheduleEngagementFollowUp(
  basePath: string,
  followUpId: string,
  body: RescheduleFollowUpRequestDTO,
): Promise<EngagementFollowUpItem> {
  const apiBase = normalizeEngagementBasePath(basePath);
  return requestEngagementJson(
    `${apiBase}/follow-ups/${followUpId}/reschedule`,
    { method: 'POST', body },
    followUpSchema,
  );
}

/**
 * Cancels an open follow-up.
 */
export async function cancelEngagementFollowUp(
  basePath: string,
  followUpId: string,
  body: CancelFollowUpRequestDTO,
): Promise<EngagementFollowUpItem> {
  const apiBase = normalizeEngagementBasePath(basePath);
  return requestEngagementJson(
    `${apiBase}/follow-ups/${followUpId}/cancel`,
    { method: 'POST', body },
    followUpSchema,
  );
}

/**
 * Fetches paginated communication logs for a CRM parent record.
 */
export async function fetchEngagementCommunications(
  basePath: string,
  page: number,
  size: number,
): Promise<EngagementCommunicationPage> {
  const apiBase = normalizeEngagementBasePath(basePath);
  const query = new URLSearchParams({ page: String(page), size: String(size) });
  return requestEngagementJson(
    `${apiBase}/communications?${query.toString()}`,
    { method: 'GET' },
    communicationPageSchema,
  );
}

/**
 * Logs a new communication entry against a CRM parent record.
 */
export async function createEngagementCommunication(
  basePath: string,
  body: CreateCommunicationRequestDTO,
): Promise<EngagementCommunicationItem> {
  const apiBase = normalizeEngagementBasePath(basePath);
  return requestEngagementJson(
    `${apiBase}/communications`,
    { method: 'POST', body },
    communicationSchema,
  );
}

/**
 * Updates an existing communication log entry.
 */
export async function updateEngagementCommunication(
  basePath: string,
  communicationLogId: string,
  body: UpdateCommunicationRequestDTO,
): Promise<EngagementCommunicationItem> {
  const apiBase = normalizeEngagementBasePath(basePath);
  return requestEngagementJson(
    `${apiBase}/communications/${communicationLogId}`,
    { method: 'PATCH', body },
    communicationSchema,
  );
}

/**
 * Soft-deletes a communication log entry.
 */
export async function deleteEngagementCommunication(
  basePath: string,
  communicationLogId: string,
): Promise<void> {
  const apiBase = normalizeEngagementBasePath(basePath);
  return requestEngagementVoid(`${apiBase}/communications/${communicationLogId}`, 'DELETE');
}

/**
 * Fetches one cursor page of unified timeline events for a CRM parent record.
 */
export async function fetchEngagementTimeline(
  basePath: string,
  cursor: string | undefined,
  size: number,
): Promise<TimelinePageResponseDTO> {
  const apiBase = normalizeEngagementBasePath(basePath);
  const query = new URLSearchParams({ size: String(size) });
  if (cursor) {
    query.set('cursor', cursor);
  }
  return requestEngagementJson(
    `${apiBase}/timeline?${query.toString()}`,
    { method: 'GET' },
    timelinePageSchema,
  );
}
