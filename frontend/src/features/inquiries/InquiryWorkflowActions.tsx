import { useQueryClient } from '@tanstack/react-query';
import { Ban } from 'lucide-react';
import { useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { showToast } from '@/components/kit/toast-store';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Label } from '@/components/ui/label';
import { NativeSelect } from '@/components/ui/native-select';
import { useAccess } from '@/features/access/useAccess';
import { useAuth } from '@/features/auth/useAuth';
import { CloseInquiryDialog } from '@/features/inquiries/CloseInquiryDialog';
import type { InquiryResponseDTO } from '@/features/inquiries/inquiries-api';
import { INQUIRY_STATUS_TYPE_CODE } from '@/features/inquiries/inquiry-constants';
import {
  useInquiryAssigneeMembersQuery,
  useInquiryMutations,
} from '@/features/inquiries/useInquiries';
import { useMasterItemsQuery } from '@/features/master/useMaster';
import { ApiProblemError } from '@/lib/problem';
import { queryKeys } from '@/lib/query-keys';

/**
 * Props for InquiryWorkflowActions.
 */
export interface InquiryWorkflowActionsProps {
  inquiry: InquiryResponseDTO;
  onRefreshInquiry: () => Promise<void>;
}

/**
 * Workflow action controls (Change status to ACTIVE items, Assign member when USERS readable,
 * and Close inquiry) rendered only when the user holds INQUIRIES write and the inquiry is open.
 */
export function InquiryWorkflowActions({ inquiry, onRefreshInquiry }: InquiryWorkflowActionsProps) {
  const { t: translate } = useTranslation();
  const queryClient = useQueryClient();
  const { tenant } = useAuth();
  const usersAccess = useAccess('USERS');
  const { changeStatus, assign } = useInquiryMutations();

  const [selectedStatusId, setSelectedStatusId] = useState('');
  const [selectedAssigneeId, setSelectedAssigneeId] = useState('');
  const [closeDialogOpen, setCloseDialogOpen] = useState(false);
  const [actionError, setActionError] = useState<unknown>(null);

  const statusItemsQuery = useMasterItemsQuery(INQUIRY_STATUS_TYPE_CODE, true, true);
  const membersQuery = useInquiryAssigneeMembersQuery(usersAccess.canRead);

  // Only active items in the ACTIVE category may be picked by hand (OPEN/CONVERTED/CLOSED are system-driven).
  const activeStatuses = (statusItemsQuery.data ?? []).filter(
    (statusItem) => statusItem.active && statusItem.category?.trim().toUpperCase() === 'ACTIVE',
  );
  const members = membersQuery.data ?? [];

  async function handleStatusSubmit(): Promise<void> {
    if (!selectedStatusId) {
      return;
    }
    setActionError(null);
    try {
      await changeStatus.mutateAsync({
        inquiryId: inquiry.id,
        payload: {
          statusItemId: selectedStatusId,
          version: inquiry.version,
        },
      });
      setSelectedStatusId('');
      showToast({ title: translate('inquiries.statusChangedToast'), variant: 'success' });
    } catch (error) {
      if (
        error instanceof ApiProblemError &&
        (error.code === 'INQUIRY_CLOSED' || error.code === 'ENGAGEMENT_PARENT_CLOSED')
      ) {
        setActionError(null);
        await onRefreshInquiry();
        return;
      }
      setActionError(error);
      if (
        error instanceof ApiProblemError &&
        error.code === 'INQUIRY_MASTER_ITEM_INVALID' &&
        tenant?.id
      ) {
        await queryClient.invalidateQueries({
          queryKey: queryKeys.masterItemsTypeScope(tenant.id, INQUIRY_STATUS_TYPE_CODE),
        });
      }
    }
  }

  async function handleAssignSubmit(): Promise<void> {
    if (!selectedAssigneeId) {
      return;
    }
    setActionError(null);
    try {
      await assign.mutateAsync({
        inquiryId: inquiry.id,
        payload: {
          assigneeUserId: selectedAssigneeId,
        },
      });
      setSelectedAssigneeId('');
      showToast({ title: translate('inquiries.assignedToast'), variant: 'success' });
    } catch (error) {
      if (
        error instanceof ApiProblemError &&
        (error.code === 'INQUIRY_CLOSED' || error.code === 'ENGAGEMENT_PARENT_CLOSED')
      ) {
        setActionError(null);
        await onRefreshInquiry();
        return;
      }
      setActionError(error);
    }
  }

  const isVersionConflict =
    actionError instanceof ApiProblemError && actionError.code === 'INQUIRY_VERSION_CONFLICT';

  return (
    <Card>
      <CardHeader>
        <CardTitle>{translate('inquiries.detail.actionsHeading')}</CardTitle>
      </CardHeader>
      <CardContent className="space-y-4">
        {actionError ? (
          <div className="space-y-2">
            <ProblemAlert error={actionError} />
            {isVersionConflict ? (
              <Button
                type="button"
                variant="outline"
                size="sm"
                onClick={async () => {
                  setActionError(null);
                  await onRefreshInquiry();
                }}
              >
                {translate('inquiries.reloadButton')}
              </Button>
            ) : null}
          </div>
        ) : null}

        <div className="grid gap-4 md:grid-cols-3">
          <div className="space-y-1.5">
            <Label htmlFor="inquiry-status-select">
              {translate('inquiries.detail.changeStatusLabel')}
            </Label>
            <div className="flex gap-2">
              <NativeSelect
                id="inquiry-status-select"
                aria-busy={statusItemsQuery.isLoading}
                value={selectedStatusId}
                onChange={(event) => setSelectedStatusId(event.target.value)}
              >
                <option value="">{translate('inquiries.detail.chooseStatusPlaceholder')}</option>
                {activeStatuses.map((statusItem) => (
                  <option key={statusItem.id} value={statusItem.id}>
                    {statusItem.label}
                  </option>
                ))}
              </NativeSelect>
              <Button
                type="button"
                variant="outline"
                disabled={
                  !selectedStatusId ||
                  selectedStatusId === inquiry.status.id ||
                  changeStatus.isPending
                }
                onClick={() => void handleStatusSubmit()}
              >
                {translate('inquiries.detail.applyStatusButton')}
              </Button>
            </div>
          </div>

          {usersAccess.canRead ? (
            <div className="space-y-1.5">
              <Label htmlFor="inquiry-assign-select">
                {translate('inquiries.detail.assignLabel')}
              </Label>
              <div className="flex gap-2">
                <NativeSelect
                  id="inquiry-assign-select"
                  aria-busy={membersQuery.isLoading}
                  value={selectedAssigneeId}
                  onChange={(event) => setSelectedAssigneeId(event.target.value)}
                >
                  <option value="">
                    {translate('inquiries.detail.chooseAssigneePlaceholder')}
                  </option>
                  {members.map((member) => (
                    <option key={member.id} value={member.id}>
                      {member.fullName?.trim() || translate('inquiries.unknownMember')}
                    </option>
                  ))}
                </NativeSelect>
                <Button
                  type="button"
                  variant="outline"
                  disabled={!selectedAssigneeId || assign.isPending}
                  onClick={() => void handleAssignSubmit()}
                >
                  {translate('inquiries.detail.assignButton')}
                </Button>
              </div>
            </div>
          ) : null}

          <div className="flex items-end">
            <Button type="button" variant="destructive" onClick={() => setCloseDialogOpen(true)}>
              <Ban className="h-4 w-4" aria-hidden="true" />
              <span>{translate('inquiries.detail.closeButton')}</span>
            </Button>
          </div>
        </div>
      </CardContent>

      <CloseInquiryDialog
        open={closeDialogOpen}
        onOpenChange={setCloseDialogOpen}
        inquiry={inquiry}
        onClosedConflictOrSuccess={onRefreshInquiry}
      />
    </Card>
  );
}
