import { Link } from '@tanstack/react-router';
import { formatDistanceToNowStrict } from 'date-fns';
import {
  AlertTriangle,
  Calendar,
  Clock,
  Mail,
  MapPin,
  MessageCircle,
  MessageSquare,
  Phone,
  type LucideIcon,
} from 'lucide-react';
import { useTranslation } from 'react-i18next';
import { StatusBadge, type StatusBadgeTone } from '@/components/kit/StatusBadge';
import { Badge } from '@/components/ui/badge';
import { MAX_VISIBLE_CONTACTS_PER_ITEM } from '@/features/follow-ups/follow-up-constants';
import type {
  ContactSummaryDTO,
  FollowUpItem,
  MasterItemSummaryDTO,
} from '@/features/follow-ups/follow-ups-api';
import { resolveParentRecordRoute } from '@/features/follow-ups/parent-type-routes';
import { formatDateTime } from '@/lib/format-date';

const MODE_ICON_BY_CODE: Record<string, LucideIcon> = {
  CALL: Phone,
  EMAIL: Mail,
  WHATSAPP: MessageCircle,
  SMS: MessageSquare,
  MEETING: Calendar,
  VISIT: MapPin,
};

const STATUS_TO_BADGE_TONE: Record<FollowUpItem['followUpStatus'], StatusBadgeTone> = {
  SCHEDULED: 'neutral',
  COMPLETED: 'success',
  RESCHEDULED: 'warning',
  CANCELLED: 'destructive',
};

/**
 * Renders the follow-up subject (linked only when PARENT_TYPE_ROUTES resolves its parent) and optional plain-text description.
 */
export function FollowUpSubjectCell({ item }: { item: FollowUpItem }) {
  const parentRoute = resolveParentRecordRoute(item.parentType, item.parentId);

  return (
    <div className="min-w-0 space-y-1">
      {parentRoute ? (
        <Link
          to={parentRoute}
          className="font-medium text-primary hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring"
        >
          {item.subject}
        </Link>
      ) : (
        <span className="font-medium text-foreground">{item.subject}</span>
      )}
      {item.description ? (
        <p className="line-clamp-2 text-xs text-muted-foreground">{item.description}</p>
      ) : null}
    </div>
  );
}

/**
 * Renders the follow-up mode with a semantic icon paired with its plain-text server label.
 */
export function FollowUpModeBadge({ mode }: { mode: MasterItemSummaryDTO }) {
  const normalizedCode = mode.code.trim().toUpperCase();
  const ModeIcon = MODE_ICON_BY_CODE[normalizedCode] ?? Clock;

  return (
    <span className="inline-flex items-center gap-1.5 text-sm text-foreground">
      <ModeIcon className="h-3.5 w-3.5 shrink-0 text-muted-foreground" aria-hidden={true} />
      <span>{mode.label}</span>
    </span>
  );
}

/**
 * Renders a StatusBadge for all four follow-up lifecycle statuses plus the server-driven Overdue badge.
 */
export function FollowUpStatusCell({ item }: { item: FollowUpItem }) {
  const { t: translate } = useTranslation();
  const statusTone = STATUS_TO_BADGE_TONE[item.followUpStatus];

  return (
    <div className="flex flex-wrap items-center gap-1.5">
      {item.overdue ? (
        <Badge variant="destructive">
          <AlertTriangle className="h-3 w-3 shrink-0" aria-hidden={true} />
          <span>{translate('followUps.overdueBadge')}</span>
        </Badge>
      ) : null}
      <StatusBadge
        tone={statusTone}
        label={translate(`followUps.statuses.${item.followUpStatus}`)}
      />
    </div>
  );
}

/**
 * Renders the due timestamp in the browser's locale/timezone alongside date-fns relative time.
 */
export function FollowUpScheduleCell({ scheduledAt }: { scheduledAt: string }) {
  const formattedTimestamp = formatDateTime(scheduledAt);
  const relativeText = formatDistanceToNowStrict(new Date(scheduledAt), { addSuffix: true });

  return (
    <div className="space-y-0.5 whitespace-nowrap">
      <p className="text-sm text-foreground">{formattedTimestamp}</p>
      <p className="text-xs text-muted-foreground">{relativeText}</p>
    </div>
  );
}

/**
 * Renders up to two linked contact names in plain text followed by "+N" when more contacts are attached.
 */
export function FollowUpContactsCell({ contacts }: { contacts: ContactSummaryDTO[] }) {
  const { t: translate } = useTranslation();

  if (contacts.length === 0) {
    return <span className="text-muted-foreground">—</span>;
  }

  const visibleContacts = contacts.slice(0, MAX_VISIBLE_CONTACTS_PER_ITEM);
  const remainingCount = contacts.length - visibleContacts.length;
  const visibleNamesText = visibleContacts.map((contact) => contact.fullName).join(', ');

  return (
    <div className="flex flex-wrap items-center gap-1.5 text-sm text-foreground">
      <span>{visibleNamesText}</span>
      {remainingCount > 0 ? (
        <Badge variant="secondary">
          {translate('followUps.moreContactsCount', { count: remainingCount })}
        </Badge>
      ) : null}
    </div>
  );
}

/**
 * Renders the translated parent record type label, falling back to the raw server code when unknown.
 */
export function FollowUpParentTypeCell({ parentType }: { parentType: string }) {
  const { t: translate } = useTranslation();
  const translatedLabel = translate(`followUps.parentTypes.${parentType}`, {
    defaultValue: parentType,
  });

  return <span className="text-sm text-muted-foreground">{translatedLabel}</span>;
}
