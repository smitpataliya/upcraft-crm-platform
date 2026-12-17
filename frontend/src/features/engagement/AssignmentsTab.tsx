import { Trash2, Users } from 'lucide-react';
import { useMemo, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ConfirmDialog } from '@/components/kit/ConfirmDialog';
import { EmptyState } from '@/components/kit/EmptyState';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { showToast } from '@/components/kit/toast-store';
import { Button } from '@/components/ui/button';
import { useAccess } from '@/features/access/useAccess';
import type { AssignmentResponseDTO } from '@/features/engagement/engagement-api';
import {
  useDeleteEngagementAssignmentMutation,
  useEngagementAssignmentsQuery,
} from '@/features/engagement/useEngagement';
import { useInquiryAssigneeMembersQuery } from '@/features/inquiries/useInquiries';
import { formatDateTime } from '@/lib/format-date';

/**
 * Props for AssignmentsTab.
 */
export interface AssignmentsTabProps {
  basePath: string;
  canWrite: boolean;
  isParentClosed: boolean;
  onParentClosed?: () => void | Promise<void>;
}

/**
 * Lists assigned team members by name (never displaying raw user UUIDs or emails)
 * and permits removing assignments when writable and the parent record is open.
 */
export function AssignmentsTab({
  basePath,
  canWrite,
  isParentClosed,
  onParentClosed,
}: AssignmentsTabProps) {
  const { t: translate } = useTranslation();
  const usersAccess = useAccess('USERS');
  const assignmentsQuery = useEngagementAssignmentsQuery(basePath);
  const membersQuery = useInquiryAssigneeMembersQuery(usersAccess.canRead);
  const deleteAssignmentMutation = useDeleteEngagementAssignmentMutation(basePath, {
    onParentClosed,
  });

  const [pendingRemoval, setPendingRemoval] = useState<AssignmentResponseDTO | null>(null);
  const [actionError, setActionError] = useState<unknown>(null);

  const memberNameById = useMemo(() => {
    const map = new Map<string, string>();
    for (const member of membersQuery.data ?? []) {
      map.set(member.id, member.fullName || translate('inquiries.unknownMember'));
    }
    return map;
  }, [membersQuery.data, translate]);

  const canModify = canWrite && !isParentClosed;

  /**
   * Resolves a safe display name for an assigned user id without exposing raw ids or emails.
   */
  function resolveMemberName(userId: string): string {
    return memberNameById.get(userId) ?? translate('inquiries.unknownMember');
  }

  /**
   * Confirms removal of the selected assignee and closes the dialog on success.
   */
  async function handleConfirmRemove(): Promise<void> {
    if (!pendingRemoval) {
      return;
    }
    setActionError(null);
    try {
      await deleteAssignmentMutation.mutateAsync(pendingRemoval.id);
      setPendingRemoval(null);
      showToast({ title: translate('engagement.people.removedToast'), variant: 'success' });
    } catch (error) {
      setActionError(error);
      setPendingRemoval(null);
    }
  }

  const assignments = assignmentsQuery.data ?? [];

  return (
    <div className="space-y-4">
      {actionError ? <ProblemAlert error={actionError} /> : null}

      {assignmentsQuery.isError ? (
        <ProblemAlert error={assignmentsQuery.error} />
      ) : assignmentsQuery.isLoading ? (
        <p className="text-sm text-muted-foreground">{translate('common.loading')}</p>
      ) : assignments.length === 0 ? (
        <EmptyState
          icon={Users}
          title={translate('engagement.people.emptyTitle')}
          description={translate('engagement.people.emptyDescription')}
        />
      ) : (
        <ul className="space-y-2">
          {assignments.map((assignment) => {
            const memberName = resolveMemberName(assignment.assigneeUserId);
            return (
              <li
                key={assignment.id}
                className="flex flex-wrap items-center justify-between gap-2 rounded-md border border-border bg-surface-subtle p-3 text-sm"
              >
                <div>
                  <p className="font-medium text-foreground">{memberName}</p>
                  <p className="text-xs text-muted-foreground">
                    {translate('engagement.people.assignedAt', {
                      date: formatDateTime(assignment.createdAt),
                    })}
                  </p>
                </div>
                {canModify ? (
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={() => setPendingRemoval(assignment)}
                    aria-label={`${translate('engagement.people.removeButton')} ${memberName}`}
                  >
                    <Trash2 className="mr-1.5 h-3.5 w-3.5" aria-hidden="true" />
                    {translate('engagement.people.removeButton')}
                  </Button>
                ) : null}
              </li>
            );
          })}
        </ul>
      )}

      <ConfirmDialog
        open={pendingRemoval !== null}
        onOpenChange={(nextOpen) => {
          if (!nextOpen) {
            setPendingRemoval(null);
          }
        }}
        title={translate('engagement.people.removeConfirmTitle', {
          name: pendingRemoval
            ? resolveMemberName(pendingRemoval.assigneeUserId)
            : translate('inquiries.unknownMember'),
        })}
        description={translate('engagement.people.removeConfirmDescription')}
        confirmLabel={translate('engagement.people.removeConfirmButton')}
        variant="destructive"
        isPending={deleteAssignmentMutation.isPending}
        onConfirm={handleConfirmRemove}
      />
    </div>
  );
}
