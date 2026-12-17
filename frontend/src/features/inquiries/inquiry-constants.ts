export const DEFAULT_INQUIRY_PAGE_SIZE = 20;
export const MAX_INQUIRY_PAGE_SIZE = 100;
export const INQUIRY_LIST_STALE_TIME_MS = 15_000;
export const INQUIRY_MASTER_STALE_TIME_MS = 60_000;
export const INQUIRY_SEARCH_DEBOUNCE_MS = 300;

export const INQUIRY_STATUS_TYPE_CODE = 'INQUIRY_STATUS';
export const INQUIRY_QUERY_TYPE_CODE = 'INQUIRY_QUERY_TYPE';

export const INQUIRY_CATEGORIES = ['OPEN', 'ACTIVE', 'CONVERTED', 'CLOSED'] as const;
export type InquiryCategory = (typeof INQUIRY_CATEGORIES)[number];

export const INQUIRY_SORT_FIELDS = ['createdAt', 'number', 'requesterName'] as const;
export type InquirySortField = (typeof INQUIRY_SORT_FIELDS)[number];

export const INQUIRY_SORT_DIRECTIONS = ['ASC', 'DESC'] as const;
export type InquirySortDirection = (typeof INQUIRY_SORT_DIRECTIONS)[number];

export const DEFAULT_INQUIRY_SORT_BY: InquirySortField = 'createdAt';
export const DEFAULT_INQUIRY_SORT_DIRECTION: InquirySortDirection = 'DESC';

export const INQUIRY_FIELD_LIMITS = {
  requesterNameMax: 200,
  requesterEmailMax: 254,
  requesterPhoneMax: 40,
  companyNameMax: 200,
  subjectMax: 200,
  messageMax: 5000,
  closeReasonMax: 500,
} as const;

const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const DATE_ONLY_PATTERN = /^\d{4}-\d{2}-\d{2}$/;

/**
 * Validates and normalizes an optional inquiry status category search parameter.
 * Unknown values return undefined so they are never forwarded to the backend.
 */
export function normalizeInquiryCategory(rawValue: unknown): InquiryCategory | undefined {
  if (typeof rawValue !== 'string') {
    return undefined;
  }
  const normalized = rawValue.trim().toUpperCase();
  return (INQUIRY_CATEGORIES as readonly string[]).includes(normalized)
    ? (normalized as InquiryCategory)
    : undefined;
}

/**
 * Validates and normalizes an optional sort field against the server allow-list.
 */
export function normalizeInquirySortBy(rawValue: unknown): InquirySortField {
  if (typeof rawValue !== 'string') {
    return DEFAULT_INQUIRY_SORT_BY;
  }
  const trimmed = rawValue.trim();
  return (INQUIRY_SORT_FIELDS as readonly string[]).includes(trimmed)
    ? (trimmed as InquirySortField)
    : DEFAULT_INQUIRY_SORT_BY;
}

/**
 * Validates and normalizes an optional sort direction against ASC / DESC.
 */
export function normalizeInquirySortDirection(rawValue: unknown): InquirySortDirection {
  if (typeof rawValue !== 'string') {
    return DEFAULT_INQUIRY_SORT_DIRECTION;
  }
  const normalized = rawValue.trim().toUpperCase();
  return (INQUIRY_SORT_DIRECTIONS as readonly string[]).includes(normalized)
    ? (normalized as InquirySortDirection)
    : DEFAULT_INQUIRY_SORT_DIRECTION;
}

/**
 * Parses a zero-based page index search parameter, defaulting to 0 when invalid.
 */
export function normalizeInquiryPageNumber(rawValue: unknown): number {
  const parsed =
    typeof rawValue === 'number'
      ? rawValue
      : typeof rawValue === 'string' && /^\d+$/.test(rawValue.trim())
        ? Number.parseInt(rawValue.trim(), 10)
        : 0;
  return Number.isSafeInteger(parsed) && parsed >= 0 ? parsed : 0;
}

/**
 * Parses a page size search parameter bounded to 1..100, defaulting to 20.
 */
export function normalizeInquiryPageSize(rawValue: unknown): number {
  const parsed =
    typeof rawValue === 'number'
      ? rawValue
      : typeof rawValue === 'string' && /^\d+$/.test(rawValue.trim())
        ? Number.parseInt(rawValue.trim(), 10)
        : DEFAULT_INQUIRY_PAGE_SIZE;
  if (!Number.isSafeInteger(parsed) || parsed < 1) {
    return DEFAULT_INQUIRY_PAGE_SIZE;
  }
  return Math.min(parsed, MAX_INQUIRY_PAGE_SIZE);
}

/**
 * Returns a trimmed UUID string when valid, or undefined when empty or malformed.
 */
export function normalizeUuidSearchParam(rawValue: unknown): string | undefined {
  if (typeof rawValue !== 'string') {
    return undefined;
  }
  const trimmed = rawValue.trim();
  return UUID_PATTERN.test(trimmed) ? trimmed : undefined;
}

/**
 * Validates a YYYY-MM-DD date string for URL filter storage without storing full timestamps or PII.
 */
export function normalizeDateInputParam(rawValue: unknown): string | undefined {
  if (typeof rawValue !== 'string') {
    return undefined;
  }
  const trimmed = rawValue.trim();
  if (!DATE_ONLY_PATTERN.test(trimmed)) {
    return undefined;
  }
  const parsedTime = Date.parse(`${trimmed}T00:00:00.000Z`);
  return Number.isNaN(parsedTime) ? undefined : trimmed;
}

/**
 * Converts a YYYY-MM-DD filter date to an ISO-8601 UTC start or end instant for the API.
 */
export function toBoundaryInstant(
  dateValue: string | undefined,
  boundary: 'start' | 'end',
): string | undefined {
  if (!dateValue) {
    return undefined;
  }
  const suffix = boundary === 'start' ? 'T00:00:00.000Z' : 'T23:59:59.999Z';
  return `${dateValue}${suffix}`;
}
