import { formatDistanceToNowStrict } from 'date-fns';

const DATE_TIME_FORMAT = new Intl.DateTimeFormat('en-GB', {
  day: 'numeric',
  month: 'short',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
});

/**
 * Formats an ISO timestamp for display in the viewer's time zone, for example "16 Dec 2026, 09:30".
 */
export function formatDateTime(isoTimestamp: string): string {
  return DATE_TIME_FORMAT.format(new Date(isoTimestamp));
}

/**
 * Describes when something ends relative to now, for example "in 3 days", and says whether it has passed.
 */
export function describeExpiry(
  isoTimestamp: string,
  now: Date = new Date(),
): { isPast: boolean; relativeText: string } {
  const target = new Date(isoTimestamp);
  return {
    isPast: target.getTime() <= now.getTime(),
    relativeText: formatDistanceToNowStrict(target, { addSuffix: true }),
  };
}
