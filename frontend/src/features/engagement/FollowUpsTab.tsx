import {
  AlertTriangle,
  CalendarClock,
  CheckCircle2,
  Pencil,
  Plus,
  RefreshCw,
  XCircle,
} from 'lucide-react';
import { useMemo, useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { ConfirmDialog } from '@/components/kit/ConfirmDialog';
import { EmptyState } from '@/components/kit/EmptyState';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { showToast } from '@/components/kit/toast-store';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import {
  Dialog,
  DialogContent,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';
import { Input } from '@/components/ui/input';
import { Label } from '@/components/ui/label';
import { NativeSelect } from '@/components/ui/native-select';
import { useAccess } from '@/features/access/useAccess';
import type { EngagementFollowUpItem } from '@/features/engagement/engagement-api';
import {
  COMMUNICATION_OUTCOME_TYPE_CODE,
  ENGAGEMENT_FIELD_LIMITS,
  FOLLOW_UP_MODE_TYPE_CODE,
  toIsoInstantString,
  toLocalDateTimeInputValue,
} from '@/features/engagement/engagement-constants';
import {
  useCancelEngagementFollowUpMutation,
  useCompleteEngagementFollowUpMutation,
  useCreateEngagementFollowUpMutation,
  useEngagementFollowUpsQuery,
  useRescheduleEngagementFollowUpMutation,
  useUpdateEngagementFollowUpMutation,
} from '@/features/engagement/useEngagement';
import { useInquiryAssigneeMembersQuery } from '@/features/inquiries/useInquiries';
import { useMasterItemsQuery } from '@/features/master/useMaster';
import { formatDateTime } from '@/lib/format-date';

/**
 * Props for FollowUpsTab.
 */
export interface FollowUpsTabProps {
  basePath: string;
  canWrite: boolean;
  isParentClosed: boolean;
  onParentClosed?: () => void | Promise<void>;
}

/**
 * Renders the Follow-ups status icon for non-color-only visual differentiation.
 */
function renderFollowUpStatusBadge(status: EngagementFollowUpItem['followUpStatus']) {
  switch (status) {
    case 'COMPLETED':
      return (
        <Badge variant="success" className="gap-1">
          <CheckCircle2 className="h-3 w-3" aria-hidden="true" />
          <span>{status}</span>
        </Badge>
      );
    case 'CANCELLED':
      return (
        <Badge variant="secondary" className="gap-1">
          <XCircle className="h-3 w-3" aria-hidden="true" />
          <span>{status}</span>
        </Badge>
      );
    case 'RESCHEDULED':
      return (
        <Badge variant="secondary" className="gap-1">
          <RefreshCw className="h-3 w-3" aria-hidden="true" />
          <span>{status}</span>
        </Badge>
      );
    default:
      return (
        <Badge variant="default" className="gap-1">
          <CalendarClock className="h-3 w-3" aria-hidden="true" />
          <span>{status}</span>
        </Badge>
      );
  }
}

/**
 * Displays record follow-ups (using strictly server `overdue === true`), and provides
 * schedule, edit, complete, reschedule, and cancel actions when writable on open records.
 */
export function FollowUpsTab({
  basePath,
  canWrite,
  isParentClosed,
  onParentClosed,
}: FollowUpsTabProps) {
  const { t: translate } = useTranslation();
  const usersAccess = useAccess('USERS');
  const [page, setPage] = useState(0);

  const followUpsQuery = useEngagementFollowUpsQuery(basePath, page);
  const canModify = canWrite && !isParentClosed;

  const [formOpen, setFormOpen] = useState(false);
  const [editingItem, setEditingItem] = useState<EngagementFollowUpItem | null>(null);
  const [subject, setSubject] = useState('');
  const [description, setDescription] = useState('');
  const [modeItemId, setModeItemId] = useState('');
  const [scheduledAtInput, setScheduledAtInput] = useState('');
  const [assigneeUserId, setAssigneeUserId] = useState('');
  const [formValidationError, setFormValidationError] = useState<string | null>(null);
  const [formSubmitError, setFormSubmitError] = useState<unknown>(null);

  const [completeTarget, setCompleteTarget] = useState<EngagementFollowUpItem | null>(null);
  const [outcomeItemId, setOutcomeItemId] = useState('');
  const [completionNote, setCompletionNote] = useState('');
  const [completeValidationError, setCompleteValidationError] = useState<string | null>(null);
  const [completeSubmitError, setCompleteSubmitError] = useState<unknown>(null);

  const [rescheduleTarget, setRescheduleTarget] = useState<EngagementFollowUpItem | null>(null);
  const [rescheduleInput, setRescheduleInput] = useState('');
  const [rescheduleValidationError, setRescheduleValidationError] = useState<string | null>(null);
  const [rescheduleSubmitError, setRescheduleSubmitError] = useState<unknown>(null);

  const [cancelTarget, setCancelTarget] = useState<EngagementFollowUpItem | null>(null);
  const [actionError, setActionError] = useState<unknown>(null);

  const modesQuery = useMasterItemsQuery(FOLLOW_UP_MODE_TYPE_CODE, true, formOpen);
  const outcomesQuery = useMasterItemsQuery(
    COMMUNICATION_OUTCOME_TYPE_CODE,
    true,
    completeTarget !== null,
  );
  const membersQuery = useInquiryAssigneeMembersQuery(usersAccess.canRead);

  const createMutation = useCreateEngagementFollowUpMutation(basePath, { onParentClosed });
  const updateMutation = useUpdateEngagementFollowUpMutation(basePath, { onParentClosed });
  const completeMutation = useCompleteEngagementFollowUpMutation(basePath, { onParentClosed });
  const rescheduleMutation = useRescheduleEngagementFollowUpMutation(basePath, { onParentClosed });
  const cancelMutation = useCancelEngagementFollowUpMutation(basePath, { onParentClosed });

  const memberNameById = useMemo(() => {
    const map = new Map<string, string>();
    for (const member of membersQuery.data ?? []) {
      map.set(member.id, member.fullName || translate('inquiries.unknownMember'));
    }
    return map;
  }, [membersQuery.data, translate]);

  /**
   * Opens the schedule dialog cleanly with empty fields.
   */
  function openCreateDialog(): void {
    setEditingItem(null);
    setSubject('');
    setDescription('');
    setModeItemId('');
    setScheduledAtInput('');
    setAssigneeUserId('');
    setFormValidationError(null);
    setFormSubmitError(null);
    setFormOpen(true);
  }

  /**
   * Opens the edit dialog prefilled with an existing scheduled follow-up's fields.
   */
  function openEditDialog(item: EngagementFollowUpItem): void {
    setEditingItem(item);
    setSubject(item.subject);
    setDescription(item.description ?? '');
    setModeItemId(item.mode.id);
    setScheduledAtInput(toLocalDateTimeInputValue(item.scheduledAt));
    setAssigneeUserId(item.assigneeUserId ?? '');
    setFormValidationError(null);
    setFormSubmitError(null);
    setFormOpen(true);
  }

  /**
   * Submits create or edit follow-up form after client-side validation.
   */
  async function handleFormSubmit(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    const trimmedSubject = subject.trim();
    if (!trimmedSubject) {
      setFormValidationError(translate('engagement.followUps.validationSubject'));
      return;
    }
    if (!modeItemId) {
      setFormValidationError(translate('engagement.followUps.validationMode'));
      return;
    }
    if (!editingItem && !scheduledAtInput.trim()) {
      setFormValidationError(translate('engagement.followUps.validationScheduledAt'));
      return;
    }
    if (editingItem && !assigneeUserId) {
      setFormValidationError(translate('engagement.followUps.validationAssignee'));
      return;
    }

    setFormValidationError(null);
    setFormSubmitError(null);

    try {
      if (editingItem) {
        await updateMutation.mutateAsync({
          followUpId: editingItem.id,
          body: {
            subject: trimmedSubject,
            description: description.trim() || undefined,
            modeItemId,
            assigneeUserId,
            version: editingItem.version,
          },
        });
        showToast({ title: translate('engagement.followUps.updatedToast'), variant: 'success' });
      } else {
        await createMutation.mutateAsync({
          subject: trimmedSubject,
          description: description.trim() || undefined,
          modeItemId,
          scheduledAt: toIsoInstantString(scheduledAtInput),
          assigneeUserId: assigneeUserId || undefined,
        });
        setPage(0);
        showToast({ title: translate('engagement.followUps.createdToast'), variant: 'success' });
      }
      setFormOpen(false);
    } catch (error) {
      setFormSubmitError(error);
    }
  }

  /**
   * Completes the selected follow-up with outcome and optional completion note.
   */
  async function handleCompleteSubmit(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    if (!completeTarget) {
      return;
    }
    if (!outcomeItemId) {
      setCompleteValidationError(translate('engagement.followUps.validationOutcome'));
      return;
    }
    setCompleteValidationError(null);
    setCompleteSubmitError(null);

    try {
      await completeMutation.mutateAsync({
        followUpId: completeTarget.id,
        body: {
          outcomeItemId,
          completionNote: completionNote.trim() || undefined,
          version: completeTarget.version,
        },
      });
      setCompleteTarget(null);
      showToast({ title: translate('engagement.followUps.completedToast'), variant: 'success' });
    } catch (error) {
      setCompleteSubmitError(error);
    }
  }

  /**
   * Reschedules the selected follow-up to a new instant.
   */
  async function handleRescheduleSubmit(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    if (!rescheduleTarget) {
      return;
    }
    if (!rescheduleInput.trim()) {
      setRescheduleValidationError(translate('engagement.followUps.validationScheduledAt'));
      return;
    }
    setRescheduleValidationError(null);
    setRescheduleSubmitError(null);

    try {
      await rescheduleMutation.mutateAsync({
        followUpId: rescheduleTarget.id,
        body: {
          scheduledAt: toIsoInstantString(rescheduleInput),
          version: rescheduleTarget.version,
        },
      });
      setRescheduleTarget(null);
      showToast({ title: translate('engagement.followUps.rescheduledToast'), variant: 'success' });
    } catch (error) {
      setRescheduleSubmitError(error);
    }
  }

  /**
   * Cancels the selected open follow-up after confirmation.
   */
  async function handleConfirmCancel(): Promise<void> {
    if (!cancelTarget) {
      return;
    }
    setActionError(null);
    try {
      await cancelMutation.mutateAsync({
        followUpId: cancelTarget.id,
        body: { version: cancelTarget.version },
      });
      setCancelTarget(null);
      showToast({ title: translate('engagement.followUps.cancelledToast'), variant: 'success' });
    } catch (error) {
      setActionError(error);
      setCancelTarget(null);
    }
  }

  const followUpsPage = followUpsQuery.data;
  const followUps = followUpsPage?.content ?? [];
  const totalPages = followUpsPage?.totalPages ?? 0;

  return (
    <div className="space-y-4">
      {canModify ? (
        <div className="flex justify-end">
          <Button type="button" size="sm" onClick={openCreateDialog}>
            <Plus className="mr-1.5 h-4 w-4" aria-hidden="true" />
            {translate('engagement.followUps.addButton')}
          </Button>
        </div>
      ) : null}

      {actionError ? <ProblemAlert error={actionError} /> : null}

      {followUpsQuery.isError ? (
        <ProblemAlert error={followUpsQuery.error} />
      ) : followUpsQuery.isLoading ? (
        <p className="text-sm text-muted-foreground">{translate('common.loading')}</p>
      ) : followUps.length === 0 ? (
        <EmptyState
          icon={CalendarClock}
          title={translate('engagement.followUps.emptyTitle')}
          description={translate('engagement.followUps.emptyDescription')}
        />
      ) : (
        <div className="space-y-3">
          <ul className="space-y-3">
            {followUps.map((followUp) => {
              const assigneeLabel = followUp.assigneeUserId
                ? (memberNameById.get(followUp.assigneeUserId) ??
                  translate('inquiries.unknownMember'))
                : null;
              const isScheduled = followUp.followUpStatus === 'SCHEDULED';

              return (
                <li
                  key={followUp.id}
                  className="rounded-md border border-border bg-surface-subtle p-3 text-sm"
                >
                  <div className="flex flex-wrap items-start justify-between gap-2">
                    <div className="space-y-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-medium text-foreground">{followUp.subject}</span>
                        {renderFollowUpStatusBadge(followUp.followUpStatus)}
                        {followUp.overdue === true ? (
                          <Badge variant="destructive" className="gap-1">
                            <AlertTriangle className="h-3 w-3" aria-hidden="true" />
                            <span>{translate('engagement.followUps.overdueBadge')}</span>
                          </Badge>
                        ) : null}
                      </div>
                      <p className="text-xs text-muted-foreground">
                        <span>{followUp.mode.label}</span>
                        {' · '}
                        <span>
                          {translate('engagement.followUps.scheduledAtPrefix', {
                            date: formatDateTime(followUp.scheduledAt),
                          })}
                        </span>
                        {assigneeLabel ? ` · ${assigneeLabel}` : ''}
                      </p>
                      {followUp.description ? (
                        <p className="whitespace-pre-wrap break-words text-foreground">
                          {followUp.description}
                        </p>
                      ) : null}
                      {followUp.outcome ? (
                        <p className="text-xs text-muted-foreground">
                          {followUp.outcome.label}
                          {followUp.completionNote ? ` — ${followUp.completionNote}` : ''}
                        </p>
                      ) : null}
                    </div>

                    {canModify && isScheduled ? (
                      <div className="flex flex-wrap gap-1.5">
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() => openEditDialog(followUp)}
                        >
                          <Pencil className="mr-1 h-3.5 w-3.5" aria-hidden="true" />
                          {translate('engagement.followUps.editButton')}
                        </Button>
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() => {
                            setCompleteTarget(followUp);
                            setOutcomeItemId('');
                            setCompletionNote('');
                            setCompleteValidationError(null);
                            setCompleteSubmitError(null);
                          }}
                        >
                          {translate('engagement.followUps.completeButton')}
                        </Button>
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() => {
                            setRescheduleTarget(followUp);
                            setRescheduleInput(toLocalDateTimeInputValue(followUp.scheduledAt));
                            setRescheduleValidationError(null);
                            setRescheduleSubmitError(null);
                          }}
                        >
                          {translate('engagement.followUps.rescheduleButton')}
                        </Button>
                        <Button
                          type="button"
                          variant="outline"
                          size="sm"
                          onClick={() => setCancelTarget(followUp)}
                        >
                          {translate('engagement.followUps.cancelButton')}
                        </Button>
                      </div>
                    ) : null}
                  </div>
                </li>
              );
            })}
          </ul>
          {totalPages > 1 ? (
            <div className="flex items-center justify-end gap-2">
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={page <= 0}
                onClick={() => setPage((current) => Math.max(0, current - 1))}
              >
                {translate('common.previous')}
              </Button>
              <Button
                type="button"
                variant="outline"
                size="sm"
                disabled={page + 1 >= totalPages}
                onClick={() => setPage((current) => current + 1)}
              >
                {translate('common.next')}
              </Button>
            </div>
          ) : null}
        </div>
      )}

      <Dialog open={formOpen} onOpenChange={setFormOpen}>
        <DialogContent>
          <DialogHeader>
            <DialogTitle>
              {editingItem
                ? translate('engagement.followUps.editTitle')
                : translate('engagement.followUps.createTitle')}
            </DialogTitle>
          </DialogHeader>
          <form onSubmit={(event) => void handleFormSubmit(event)} className="space-y-3" noValidate>
            {formSubmitError ? <ProblemAlert error={formSubmitError} /> : null}
            {formValidationError ? (
              <p role="alert" className="text-xs text-destructive">
                {formValidationError}
              </p>
            ) : null}
            <div>
              <Label htmlFor="follow-up-subject">
                {translate('engagement.followUps.subjectLabel')}
              </Label>
              <Input
                id="follow-up-subject"
                value={subject}
                maxLength={ENGAGEMENT_FIELD_LIMITS.followUpSubjectMax}
                onChange={(event) => setSubject(event.target.value)}
              />
            </div>
            <div>
              <Label htmlFor="follow-up-mode">{translate('engagement.followUps.modeLabel')}</Label>
              <NativeSelect
                id="follow-up-mode"
                value={modeItemId}
                onChange={(event) => setModeItemId(event.target.value)}
              >
                <option value="">{translate('engagement.followUps.chooseMode')}</option>
                {(modesQuery.data ?? []).map((modeItem) => (
                  <option key={modeItem.id} value={modeItem.id}>
                    {modeItem.label}
                  </option>
                ))}
              </NativeSelect>
            </div>
            {!editingItem ? (
              <div>
                <Label htmlFor="follow-up-scheduled-at">
                  {translate('engagement.followUps.scheduledAtLabel')}
                </Label>
                <Input
                  id="follow-up-scheduled-at"
                  type="datetime-local"
                  value={scheduledAtInput}
                  onChange={(event) => setScheduledAtInput(event.target.value)}
                />
              </div>
            ) : null}
            {usersAccess.canRead ? (
              <div>
                <Label htmlFor="follow-up-assignee">
                  {translate('engagement.followUps.assigneeLabel')}
                </Label>
                <NativeSelect
                  id="follow-up-assignee"
                  value={assigneeUserId}
                  onChange={(event) => setAssigneeUserId(event.target.value)}
                >
                  <option value="">
                    {translate('inquiries.detail.chooseAssigneePlaceholder')}
                  </option>
                  {(membersQuery.data ?? []).map((member) => (
                    <option key={member.id} value={member.id}>
                      {member.fullName}
                    </option>
                  ))}
                </NativeSelect>
              </div>
            ) : null}
            <div>
              <Label htmlFor="follow-up-description">
                {translate('engagement.followUps.descriptionLabel')}
              </Label>
              <textarea
                id="follow-up-description"
                rows={2}
                value={description}
                maxLength={ENGAGEMENT_FIELD_LIMITS.followUpDescriptionMax}
                onChange={(event) => setDescription(event.target.value)}
                className="mt-1 flex w-full rounded-md border border-border-strong bg-surface px-3 py-2 text-sm text-foreground shadow-xs focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring"
              />
            </div>
            <DialogFooter>
              <Button type="button" variant="outline" onClick={() => setFormOpen(false)}>
                {translate('common.cancel')}
              </Button>
              <Button type="submit" disabled={createMutation.isPending || updateMutation.isPending}>
                {editingItem
                  ? translate('engagement.followUps.saveSubmit')
                  : translate('engagement.followUps.createSubmit')}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      <Dialog
        open={completeTarget !== null}
        onOpenChange={(nextOpen) => {
          if (!nextOpen) {
            setCompleteTarget(null);
          }
        }}
      >
        <DialogContent>
          <DialogHeader>
            <DialogTitle>{translate('engagement.followUps.completeTitle')}</DialogTitle>
          </DialogHeader>
          <form
            onSubmit={(event) => void handleCompleteSubmit(event)}
            className="space-y-3"
            noValidate
          >
            {completeSubmitError ? <ProblemAlert error={completeSubmitError} /> : null}
            {completeValidationError ? (
              <p role="alert" className="text-xs text-destructive">
                {completeValidationError}
              </p>
            ) : null}
            <div>
              <Label htmlFor="follow-up-outcome">
                {translate('engagement.followUps.outcomeLabel')}
              </Label>
              <NativeSelect
                id="follow-up-outcome"
                value={outcomeItemId}
                onChange={(event) => setOutcomeItemId(event.target.value)}
              >
                <option value="">{translate('engagement.followUps.chooseOutcome')}</option>
                {(outcomesQuery.data ?? []).map((outcomeItem) => (
                  <option key={outcomeItem.id} value={outcomeItem.id}>
                    {outcomeItem.label}
                  </option>
                ))}
              </NativeSelect>
            </div>
            <div>
              <Label htmlFor="follow-up-completion-note">
                {translate('engagement.followUps.completionNoteLabel')}
              </Label>
              <textarea
                id="follow-up-completion-note"
                rows={2}
                value={completionNote}
                maxLength={ENGAGEMENT_FIELD_LIMITS.completionNoteMax}
                onChange={(event) => setCompletionNote(event.target.value)}
                className="mt-1 flex w-full rounded-md border border-border-strong bg-surface px-3 py-2 text-sm text-foreground shadow-xs focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring"
              />
            </div>
            <DialogFooter>
              <Button type="button" variant="outline" onClick={() => setCompleteTarget(null)}>
                {translate('common.cancel')}
              </Button>
              <Button type="submit" disabled={completeMutation.isPending}>
                {translate('engagement.followUps.completeSubmit')}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      <Dialog
        open={rescheduleTarget !== null}
        onOpenChange={(nextOpen) => {
          if (!nextOpen) {
            setRescheduleTarget(null);
          }
        }}
      >
        <DialogContent>
          <DialogHeader>
            <DialogTitle>{translate('engagement.followUps.rescheduleTitle')}</DialogTitle>
          </DialogHeader>
          <form
            onSubmit={(event) => void handleRescheduleSubmit(event)}
            className="space-y-3"
            noValidate
          >
            {rescheduleSubmitError ? <ProblemAlert error={rescheduleSubmitError} /> : null}
            {rescheduleValidationError ? (
              <p role="alert" className="text-xs text-destructive">
                {rescheduleValidationError}
              </p>
            ) : null}
            <div>
              <Label htmlFor="follow-up-reschedule-at">
                {translate('engagement.followUps.scheduledAtLabel')}
              </Label>
              <Input
                id="follow-up-reschedule-at"
                type="datetime-local"
                value={rescheduleInput}
                onChange={(event) => setRescheduleInput(event.target.value)}
              />
            </div>
            <DialogFooter>
              <Button type="button" variant="outline" onClick={() => setRescheduleTarget(null)}>
                {translate('common.cancel')}
              </Button>
              <Button type="submit" disabled={rescheduleMutation.isPending}>
                {translate('engagement.followUps.rescheduleSubmit')}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      <ConfirmDialog
        open={cancelTarget !== null}
        onOpenChange={(nextOpen) => {
          if (!nextOpen) {
            setCancelTarget(null);
          }
        }}
        title={translate('engagement.followUps.cancelConfirmTitle')}
        description={translate('engagement.followUps.cancelConfirmDescription')}
        confirmLabel={translate('engagement.followUps.cancelConfirmButton')}
        variant="destructive"
        isPending={cancelMutation.isPending}
        onConfirm={handleConfirmCancel}
      />
    </div>
  );
}
