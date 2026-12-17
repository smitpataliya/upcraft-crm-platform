export const ENGAGEMENT_LIST_PAGE_SIZE = 20;
export const ENGAGEMENT_TIMELINE_PAGE_SIZE = 20;
export const ENGAGEMENT_STALE_TIME_MS = 15_000;
export const ENGAGEMENT_MASTER_STALE_TIME_MS = 60_000;

export const FOLLOW_UP_MODE_TYPE_CODE = 'FOLLOW_UP_MODE';
export const COMMUNICATION_TYPE_CODE = 'COMMUNICATION_TYPE';
export const COMMUNICATION_OUTCOME_TYPE_CODE = 'COMMUNICATION_OUTCOME';

export const ENGAGEMENT_TABS = [
  'notes',
  'people',
  'followUps',
  'conversations',
  'timeline',
] as const;

export type EngagementTabKey = (typeof ENGAGEMENT_TABS)[number];

export const COMMUNICATION_DIRECTIONS = ['INBOUND', 'OUTBOUND'] as const;
export type CommunicationDirection = (typeof COMMUNICATION_DIRECTIONS)[number];

export const ENGAGEMENT_FIELD_LIMITS = {
  noteBodyMax: 4000,
  followUpSubjectMax: 200,
  followUpDescriptionMax: 2000,
  completionNoteMax: 1000,
  communicationSubjectMax: 200,
  communicationAgendaMax: 2000,
  communicationCommentMax: 4000,
} as const;

/**
 * Normalizes a caller-supplied record base path so both `/inquiries/{id}` and
 * `/api/v1/inquiries/{id}` resolve cleanly under the `/api/v1` API prefix.
 */
export function normalizeEngagementBasePath(basePath: string): string {
  const trimmed = basePath.trim().replace(/\/+$/, '');
  if (trimmed.startsWith('/api/v1/')) {
    return trimmed;
  }
  return trimmed.startsWith('/') ? `/api/v1${trimmed}` : `/api/v1/${trimmed}`;
}

/**
 * Formats an ISO-8601 instant into a local `datetime-local` input value (YYYY-MM-DDTHH:mm).
 */
export function toLocalDateTimeInputValue(isoTimestamp?: string | null): string {
  if (!isoTimestamp) {
    return '';
  }
  const parsed = new Date(isoTimestamp);
  if (Number.isNaN(parsed.getTime())) {
    return '';
  }
  const year = parsed.getFullYear();
  const month = String(parsed.getMonth() + 1).padStart(2, '0');
  const day = String(parsed.getDate()).padStart(2, '0');
  const hours = String(parsed.getHours()).padStart(2, '0');
  const minutes = String(parsed.getMinutes()).padStart(2, '0');
  return `${year}-${month}-${day}T${hours}:${minutes}`;
}

/**
 * Converts a `datetime-local` (or ISO) string to an ISO-8601 UTC instant string.
 */
export function toIsoInstantString(dateTimeInput: string): string {
  const trimmed = dateTimeInput.trim();
  if (!trimmed) {
    return '';
  }
  const parsed = new Date(trimmed);
  if (Number.isNaN(parsed.getTime())) {
    return trimmed;
  }
  return parsed.toISOString();
}
