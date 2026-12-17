import { ArrowDownLeft, ArrowUpRight, MessageSquare, Pencil, Plus, Trash2 } from 'lucide-react';
import { useState, type FormEvent } from 'react';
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
import type { EngagementCommunicationItem } from '@/features/engagement/engagement-api';
import {
  COMMUNICATION_DIRECTIONS,
  COMMUNICATION_OUTCOME_TYPE_CODE,
  COMMUNICATION_TYPE_CODE,
  ENGAGEMENT_FIELD_LIMITS,
  toIsoInstantString,
  toLocalDateTimeInputValue,
  type CommunicationDirection,
} from '@/features/engagement/engagement-constants';
import {
  useCreateEngagementCommunicationMutation,
  useDeleteEngagementCommunicationMutation,
  useEngagementCommunicationsQuery,
  useUpdateEngagementCommunicationMutation,
} from '@/features/engagement/useEngagement';
import { useMasterItemsQuery } from '@/features/master/useMaster';
import { formatDateTime } from '@/lib/format-date';

/**
 * Props for CommunicationsTab.
 */
export interface CommunicationsTabProps {
  basePath: string;
  canWrite: boolean;
  isParentClosed: boolean;
  onParentClosed?: () => void | Promise<void>;
}

/**
 * Lists conversation logs (calls, emails, meetings) and lets writable users log, edit,
 * or delete entries when the parent record is open.
 */
export function CommunicationsTab({
  basePath,
  canWrite,
  isParentClosed,
  onParentClosed,
}: CommunicationsTabProps) {
  const { t: translate } = useTranslation();
  const [page, setPage] = useState(0);
  const canModify = canWrite && !isParentClosed;

  const communicationsQuery = useEngagementCommunicationsQuery(basePath, page);

  const [formOpen, setFormOpen] = useState(false);
  const [editingItem, setEditingItem] = useState<EngagementCommunicationItem | null>(null);
  const [typeItemId, setTypeItemId] = useState('');
  const [direction, setDirection] = useState<CommunicationDirection>('OUTBOUND');
  const [subject, setSubject] = useState('');
  const [startedAtInput, setStartedAtInput] = useState('');
  const [durationInput, setDurationInput] = useState('');
  const [outcomeItemId, setOutcomeItemId] = useState('');
  const [agenda, setAgenda] = useState('');
  const [comment, setComment] = useState('');
  const [formValidationError, setFormValidationError] = useState<string | null>(null);
  const [formSubmitError, setFormSubmitError] = useState<unknown>(null);

  const [deleteTarget, setDeleteTarget] = useState<EngagementCommunicationItem | null>(null);
  const [actionError, setActionError] = useState<unknown>(null);

  const typesQuery = useMasterItemsQuery(COMMUNICATION_TYPE_CODE, true, formOpen);
  const outcomesQuery = useMasterItemsQuery(COMMUNICATION_OUTCOME_TYPE_CODE, true, formOpen);

  const createMutation = useCreateEngagementCommunicationMutation(basePath, { onParentClosed });
  const updateMutation = useUpdateEngagementCommunicationMutation(basePath, { onParentClosed });
  const deleteMutation = useDeleteEngagementCommunicationMutation(basePath, { onParentClosed });

  /**
   * Opens the modal dialog to log a new conversation entry.
   */
  function openCreateDialog(): void {
    setEditingItem(null);
    setTypeItemId('');
    setDirection('OUTBOUND');
    setSubject('');
    setStartedAtInput('');
    setDurationInput('');
    setOutcomeItemId('');
    setAgenda('');
    setComment('');
    setFormValidationError(null);
    setFormSubmitError(null);
    setFormOpen(true);
  }

  /**
   * Opens the modal dialog prefilled with an existing conversation log.
   */
  function openEditDialog(item: EngagementCommunicationItem): void {
    setEditingItem(item);
    setTypeItemId(item.type.id);
    setDirection(item.direction);
    setSubject(item.subject);
    setStartedAtInput(toLocalDateTimeInputValue(item.startedAt));
    setDurationInput(
      item.durationMinutes !== null && item.durationMinutes !== undefined
        ? String(item.durationMinutes)
        : '',
    );
    setOutcomeItemId(item.outcome?.id ?? '');
    setAgenda(item.agenda ?? '');
    setComment(item.comment ?? '');
    setFormValidationError(null);
    setFormSubmitError(null);
    setFormOpen(true);
  }

  /**
   * Validates and submits a create or update request for a conversation log.
   */
  async function handleFormSubmit(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    const trimmedSubject = subject.trim();
    if (!typeItemId) {
      setFormValidationError(translate('engagement.communications.validationType'));
      return;
    }
    if (!trimmedSubject) {
      setFormValidationError(translate('engagement.communications.validationSubject'));
      return;
    }
    if (!startedAtInput.trim()) {
      setFormValidationError(translate('engagement.communications.validationStartedAt'));
      return;
    }

    const parsedDuration =
      durationInput.trim() && /^\d+$/.test(durationInput.trim())
        ? Number.parseInt(durationInput.trim(), 10)
        : undefined;

    setFormValidationError(null);
    setFormSubmitError(null);

    try {
      const payload = {
        typeItemId,
        direction,
        subject: trimmedSubject,
        startedAt: toIsoInstantString(startedAtInput),
        durationMinutes: parsedDuration,
        outcomeItemId: outcomeItemId || undefined,
        agenda: agenda.trim() || undefined,
        comment: comment.trim() || undefined,
      };
      if (editingItem) {
        await updateMutation.mutateAsync({
          communicationLogId: editingItem.id,
          body: {
            ...payload,
            version: editingItem.version,
          },
        });
        showToast({
          title: translate('engagement.communications.updatedToast'),
          variant: 'success',
        });
      } else {
        await createMutation.mutateAsync(payload);
        setPage(0);
        showToast({
          title: translate('engagement.communications.createdToast'),
          variant: 'success',
        });
      }
      setFormOpen(false);
    } catch (error) {
      setFormSubmitError(error);
    }
  }

  /**
   * Deletes the selected conversation log after confirmation.
   */
  async function handleConfirmDelete(): Promise<void> {
    if (!deleteTarget) {
      return;
    }
    setActionError(null);
    try {
      await deleteMutation.mutateAsync(deleteTarget.id);
      setDeleteTarget(null);
      showToast({ title: translate('engagement.communications.deletedToast'), variant: 'success' });
    } catch (error) {
      setActionError(error);
      setDeleteTarget(null);
    }
  }

  const pageData = communicationsQuery.data;
  const items = pageData?.content ?? [];
  const totalPages = pageData?.totalPages ?? 0;

  return (
    <div className="space-y-4">
      {canModify ? (
        <div className="flex justify-end">
          <Button type="button" size="sm" onClick={openCreateDialog}>
            <Plus className="mr-1.5 h-4 w-4" aria-hidden="true" />
            {translate('engagement.communications.addButton')}
          </Button>
        </div>
      ) : null}

      {actionError ? <ProblemAlert error={actionError} /> : null}

      {communicationsQuery.isError ? (
        <ProblemAlert error={communicationsQuery.error} />
      ) : communicationsQuery.isLoading ? (
        <p className="text-sm text-muted-foreground">{translate('common.loading')}</p>
      ) : items.length === 0 ? (
        <EmptyState
          icon={MessageSquare}
          title={translate('engagement.communications.emptyTitle')}
          description={translate('engagement.communications.emptyDescription')}
        />
      ) : (
        <div className="space-y-3">
          <ul className="space-y-3">
            {items.map((item) => (
              <li
                key={item.id}
                className="rounded-md border border-border bg-surface-subtle p-3 text-sm"
              >
                <div className="flex flex-wrap items-start justify-between gap-2">
                  <div className="space-y-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-medium text-foreground">{item.subject}</span>
                      <Badge variant="secondary" className="gap-1">
                        {item.direction === 'INBOUND' ? (
                          <ArrowDownLeft className="h-3 w-3" aria-hidden="true" />
                        ) : (
                          <ArrowUpRight className="h-3 w-3" aria-hidden="true" />
                        )}
                        <span>
                          {translate(`engagement.communications.directions.${item.direction}`)}
                        </span>
                      </Badge>
                      <Badge variant="outline">{item.type.label}</Badge>
                    </div>
                    <p className="text-xs text-muted-foreground">
                      <span>{formatDateTime(item.startedAt)}</span>
                      {item.durationMinutes !== null && item.durationMinutes !== undefined
                        ? ` · ${translate('engagement.communications.durationValue', {
                            minutes: item.durationMinutes,
                          })}`
                        : ''}
                      {item.outcome ? ` · ${item.outcome.label}` : ''}
                    </p>
                    {item.agenda ? (
                      <p className="whitespace-pre-wrap break-words text-foreground">
                        {item.agenda}
                      </p>
                    ) : null}
                    {item.comment ? (
                      <p className="whitespace-pre-wrap break-words text-muted-foreground">
                        {item.comment}
                      </p>
                    ) : null}
                  </div>
                  {canModify ? (
                    <div className="flex flex-wrap gap-1.5">
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        onClick={() => openEditDialog(item)}
                      >
                        <Pencil className="mr-1 h-3.5 w-3.5" aria-hidden="true" />
                        {translate('engagement.communications.editButton')}
                      </Button>
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        onClick={() => setDeleteTarget(item)}
                      >
                        <Trash2 className="mr-1 h-3.5 w-3.5" aria-hidden="true" />
                        {translate('engagement.communications.deleteButton')}
                      </Button>
                    </div>
                  ) : null}
                </div>
              </li>
            ))}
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
                ? translate('engagement.communications.editTitle')
                : translate('engagement.communications.createTitle')}
            </DialogTitle>
          </DialogHeader>
          <form onSubmit={(event) => void handleFormSubmit(event)} className="space-y-3" noValidate>
            {formSubmitError ? <ProblemAlert error={formSubmitError} /> : null}
            {formValidationError ? (
              <p role="alert" className="text-xs text-destructive">
                {formValidationError}
              </p>
            ) : null}
            <div className="grid gap-3 sm:grid-cols-2">
              <div>
                <Label htmlFor="comm-type">
                  {translate('engagement.communications.typeLabel')}
                </Label>
                <NativeSelect
                  id="comm-type"
                  value={typeItemId}
                  onChange={(event) => setTypeItemId(event.target.value)}
                >
                  <option value="">{translate('engagement.communications.chooseType')}</option>
                  {(typesQuery.data ?? []).map((typeItem) => (
                    <option key={typeItem.id} value={typeItem.id}>
                      {typeItem.label}
                    </option>
                  ))}
                </NativeSelect>
              </div>
              <div>
                <Label htmlFor="comm-direction">
                  {translate('engagement.communications.directionLabel')}
                </Label>
                <NativeSelect
                  id="comm-direction"
                  value={direction}
                  onChange={(event) => setDirection(event.target.value as CommunicationDirection)}
                >
                  {COMMUNICATION_DIRECTIONS.map((dir) => (
                    <option key={dir} value={dir}>
                      {translate(`engagement.communications.directions.${dir}`)}
                    </option>
                  ))}
                </NativeSelect>
              </div>
            </div>
            <div>
              <Label htmlFor="comm-subject">
                {translate('engagement.communications.subjectLabel')}
              </Label>
              <Input
                id="comm-subject"
                value={subject}
                maxLength={ENGAGEMENT_FIELD_LIMITS.communicationSubjectMax}
                onChange={(event) => setSubject(event.target.value)}
              />
            </div>
            <div className="grid gap-3 sm:grid-cols-2">
              <div>
                <Label htmlFor="comm-started-at">
                  {translate('engagement.communications.startedAtLabel')}
                </Label>
                <Input
                  id="comm-started-at"
                  type="datetime-local"
                  value={startedAtInput}
                  onChange={(event) => setStartedAtInput(event.target.value)}
                />
              </div>
              <div>
                <Label htmlFor="comm-duration">
                  {translate('engagement.communications.durationLabel')}
                </Label>
                <Input
                  id="comm-duration"
                  type="number"
                  min={0}
                  value={durationInput}
                  onChange={(event) => setDurationInput(event.target.value)}
                />
              </div>
            </div>
            <div>
              <Label htmlFor="comm-outcome">
                {translate('engagement.communications.outcomeLabel')}
              </Label>
              <NativeSelect
                id="comm-outcome"
                value={outcomeItemId}
                onChange={(event) => setOutcomeItemId(event.target.value)}
              >
                <option value="">{translate('engagement.communications.noOutcome')}</option>
                {(outcomesQuery.data ?? []).map((outcomeItem) => (
                  <option key={outcomeItem.id} value={outcomeItem.id}>
                    {outcomeItem.label}
                  </option>
                ))}
              </NativeSelect>
            </div>
            <div>
              <Label htmlFor="comm-agenda">
                {translate('engagement.communications.agendaLabel')}
              </Label>
              <textarea
                id="comm-agenda"
                rows={2}
                value={agenda}
                maxLength={ENGAGEMENT_FIELD_LIMITS.communicationAgendaMax}
                onChange={(event) => setAgenda(event.target.value)}
                className="mt-1 flex w-full rounded-md border border-border-strong bg-surface px-3 py-2 text-sm text-foreground shadow-xs focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring"
              />
            </div>
            <div>
              <Label htmlFor="comm-comment">
                {translate('engagement.communications.commentLabel')}
              </Label>
              <textarea
                id="comm-comment"
                rows={2}
                value={comment}
                maxLength={ENGAGEMENT_FIELD_LIMITS.communicationCommentMax}
                onChange={(event) => setComment(event.target.value)}
                className="mt-1 flex w-full rounded-md border border-border-strong bg-surface px-3 py-2 text-sm text-foreground shadow-xs focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring"
              />
            </div>
            <DialogFooter>
              <Button type="button" variant="outline" onClick={() => setFormOpen(false)}>
                {translate('common.cancel')}
              </Button>
              <Button type="submit" disabled={createMutation.isPending || updateMutation.isPending}>
                {editingItem
                  ? translate('engagement.communications.saveSubmit')
                  : translate('engagement.communications.createSubmit')}
              </Button>
            </DialogFooter>
          </form>
        </DialogContent>
      </Dialog>

      <ConfirmDialog
        open={deleteTarget !== null}
        onOpenChange={(nextOpen) => {
          if (!nextOpen) {
            setDeleteTarget(null);
          }
        }}
        title={translate('engagement.communications.deleteConfirmTitle')}
        description={translate('engagement.communications.deleteConfirmDescription')}
        confirmLabel={translate('engagement.communications.deleteConfirmButton')}
        variant="destructive"
        isPending={deleteMutation.isPending}
        onConfirm={handleConfirmDelete}
      />
    </div>
  );
}
