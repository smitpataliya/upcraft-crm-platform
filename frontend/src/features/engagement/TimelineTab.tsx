import { History } from 'lucide-react';
import { useMemo } from 'react';
import { useTranslation } from 'react-i18next';
import { EmptyState } from '@/components/kit/EmptyState';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { Button } from '@/components/ui/button';
import { useAccess } from '@/features/access/useAccess';
import { useEngagementTimelineInfiniteQuery } from '@/features/engagement/useEngagement';
import { useInquiryAssigneeMembersQuery } from '@/features/inquiries/useInquiries';
import { formatDateTime } from '@/lib/format-date';

/**
 * Props for TimelineTab.
 */
export interface TimelineTabProps {
  basePath: string;
}

/**
 * Renders the unified cursor-paginated timeline newest-first with translated event labels
 * (falling back to the raw server eventType when an unknown code appears).
 */
export function TimelineTab({ basePath }: TimelineTabProps) {
  const { t: translate, i18n } = useTranslation();
  const usersAccess = useAccess('USERS');
  const timelineQuery = useEngagementTimelineInfiniteQuery(basePath);
  const membersQuery = useInquiryAssigneeMembersQuery(usersAccess.canRead);

  const memberNameById = useMemo(() => {
    const map = new Map<string, string>();
    for (const member of membersQuery.data ?? []) {
      map.set(member.id, member.fullName || translate('inquiries.unknownMember'));
    }
    return map;
  }, [membersQuery.data, translate]);

  const events = useMemo(
    () => timelineQuery.data?.pages.flatMap((page) => page.content) ?? [],
    [timelineQuery.data],
  );

  /**
   * Resolves a translated label for an engagement timeline event type, or returns the code as-is.
   */
  function resolveEventLabel(eventType: string): string {
    const translationKey = `engagement.timeline.events.${eventType}`;
    return i18n.exists(translationKey) ? translate(translationKey) : eventType;
  }

  return (
    <div className="space-y-4">
      {timelineQuery.isError ? (
        <ProblemAlert error={timelineQuery.error} />
      ) : timelineQuery.isLoading ? (
        <p className="text-sm text-muted-foreground">{translate('common.loading')}</p>
      ) : events.length === 0 ? (
        <EmptyState
          icon={History}
          title={translate('engagement.timeline.emptyTitle')}
          description={translate('engagement.timeline.emptyDescription')}
        />
      ) : (
        <div className="space-y-3">
          <ol className="space-y-2">
            {events.map((eventItem) => {
              const actorName = eventItem.actorUserId
                ? (memberNameById.get(eventItem.actorUserId) ??
                  translate('inquiries.unknownMember'))
                : null;
              return (
                <li
                  key={eventItem.id}
                  className="rounded-md border border-border bg-surface-subtle p-3 text-sm"
                >
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <span className="font-medium text-foreground">
                      {resolveEventLabel(eventItem.eventType)}
                    </span>
                    <span className="text-xs text-muted-foreground">
                      {formatDateTime(eventItem.occurredAt)}
                    </span>
                  </div>
                  <p className="mt-1 whitespace-pre-wrap break-words text-foreground">
                    {eventItem.summary}
                  </p>
                  {actorName ? (
                    <p className="mt-1 text-xs text-muted-foreground">{actorName}</p>
                  ) : null}
                </li>
              );
            })}
          </ol>
          {timelineQuery.hasNextPage ? (
            <div className="flex justify-center">
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={timelineQuery.isFetchingNextPage}
                onClick={() => void timelineQuery.fetchNextPage()}
              >
                {timelineQuery.isFetchingNextPage
                  ? translate('engagement.timeline.loadingMore')
                  : translate('engagement.timeline.loadMore')}
              </Button>
            </div>
          ) : null}
        </div>
      )}
    </div>
  );
}
