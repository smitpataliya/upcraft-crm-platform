/**
 * Static constants and normalizers for the My follow-ups queue screen.
 */

export const FOLLOW_UP_QUEUE_STALE_TIME_MS = 15_000;
export const DEFAULT_FOLLOW_UP_PAGE_SIZE = 20;
export const MAX_FOLLOW_UP_PAGE_SIZE = 100;
export const MAX_VISIBLE_CONTACTS_PER_ITEM = 2;

export const FOLLOW_UP_BUCKETS = ['all', 'overdue', 'today', 'upcoming'] as const;

/**
 * Filter bucket values supported in the /follow-ups queue URL and tabs.
 */
export type FollowUpBucketFilter = (typeof FOLLOW_UP_BUCKETS)[number];

/**
 * API bucket values sent to GET /api/v1/follow-ups when filtering a specific bucket.
 */
export type ApiFollowUpBucket = Exclude<FollowUpBucketFilter, 'all'>;

/**
 * Normalizes an arbitrary URL search bucket value to a supported bucket filter, falling back to "all".
 */
export function normalizeFollowUpBucket(rawBucket: string | undefined): FollowUpBucketFilter {
  if (!rawBucket) {
    return 'all';
  }
  const normalizedValue = rawBucket.trim().toLowerCase();
  if (
    normalizedValue === 'overdue' ||
    normalizedValue === 'today' ||
    normalizedValue === 'upcoming'
  ) {
    return normalizedValue;
  }
  return 'all';
}

/**
 * Converts a UI bucket filter to the optional API query string parameter (omitting "all").
 */
export function toApiFollowUpBucket(bucket: FollowUpBucketFilter): ApiFollowUpBucket | undefined {
  return bucket === 'all' ? undefined : bucket;
}
