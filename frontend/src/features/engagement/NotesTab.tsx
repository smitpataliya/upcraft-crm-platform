import { FileText } from 'lucide-react';
import { useState, type FormEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { EmptyState } from '@/components/kit/EmptyState';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { showToast } from '@/components/kit/toast-store';
import { Button } from '@/components/ui/button';
import { Label } from '@/components/ui/label';
import { ENGAGEMENT_FIELD_LIMITS } from '@/features/engagement/engagement-constants';
import {
  useCreateEngagementNoteMutation,
  useEngagementNotesQuery,
} from '@/features/engagement/useEngagement';
import { formatDateTime } from '@/lib/format-date';

const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

/**
 * Props for NotesTab.
 */
export interface NotesTabProps {
  basePath: string;
  canWrite: boolean;
  isParentClosed: boolean;
  onParentClosed?: () => void | Promise<void>;
}

/**
 * Renders the internal Notes list and, when allowed on open records, an add-note form.
 */
export function NotesTab({ basePath, canWrite, isParentClosed, onParentClosed }: NotesTabProps) {
  const { t: translate } = useTranslation();
  const [page, setPage] = useState(0);
  const [noteBody, setNoteBody] = useState('');
  const [validationError, setValidationError] = useState<string | null>(null);
  const [submitError, setSubmitError] = useState<unknown>(null);

  const notesQuery = useEngagementNotesQuery(basePath, page);
  const createNoteMutation = useCreateEngagementNoteMutation(basePath, { onParentClosed });
  const canModify = canWrite && !isParentClosed;

  /**
   * Validates and submits a new internal note for the current record.
   */
  async function handleAddNote(event: FormEvent<HTMLFormElement>): Promise<void> {
    event.preventDefault();
    const trimmed = noteBody.trim();
    if (!trimmed) {
      setValidationError(translate('engagement.notes.validationRequired'));
      return;
    }
    if (trimmed.length > ENGAGEMENT_FIELD_LIMITS.noteBodyMax) {
      setValidationError(translate('engagement.notes.validationTooLong'));
      return;
    }
    setValidationError(null);
    setSubmitError(null);
    try {
      await createNoteMutation.mutateAsync({ body: trimmed });
      setNoteBody('');
      setPage(0);
      showToast({ title: translate('engagement.notes.addedToast'), variant: 'success' });
    } catch (error) {
      setSubmitError(error);
    }
  }

  const notesPage = notesQuery.data;
  const notes = notesPage?.content ?? [];
  const totalPages = notesPage?.totalPages ?? 0;

  return (
    <div className="space-y-4">
      {canModify ? (
        <form onSubmit={(event) => void handleAddNote(event)} className="space-y-2" noValidate>
          {submitError ? <ProblemAlert error={submitError} /> : null}
          <div>
            <Label htmlFor="engagement-note-body">{translate('engagement.notes.bodyLabel')}</Label>
            <textarea
              id="engagement-note-body"
              rows={3}
              value={noteBody}
              onChange={(event) => {
                setNoteBody(event.target.value);
                if (validationError) {
                  setValidationError(null);
                }
              }}
              placeholder={translate('engagement.notes.bodyPlaceholder')}
              aria-invalid={validationError ? 'true' : undefined}
              className="mt-1 flex w-full rounded-md border border-border-strong bg-surface px-3 py-2 text-sm text-foreground shadow-xs placeholder:text-muted-foreground focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring"
            />
            {validationError ? (
              <p role="alert" className="mt-1 text-xs text-destructive">
                {validationError}
              </p>
            ) : null}
          </div>
          <div className="flex justify-end">
            <Button type="submit" disabled={createNoteMutation.isPending}>
              {createNoteMutation.isPending
                ? translate('engagement.notes.submitting')
                : translate('engagement.notes.submit')}
            </Button>
          </div>
        </form>
      ) : null}

      {notesQuery.isError ? (
        <ProblemAlert error={notesQuery.error} />
      ) : notesQuery.isLoading ? (
        <p className="text-sm text-muted-foreground">{translate('common.loading')}</p>
      ) : notes.length === 0 ? (
        <EmptyState
          icon={FileText}
          title={translate('engagement.notes.emptyTitle')}
          description={translate('engagement.notes.emptyDescription')}
        />
      ) : (
        <div className="space-y-3">
          <ul className="space-y-3">
            {notes.map((note) => {
              const authorLabel = UUID_REGEX.test(note.createdBy)
                ? translate('inquiries.unknownMember')
                : note.createdBy;
              return (
                <li
                  key={note.id}
                  className="rounded-md border border-border bg-surface-subtle p-3 text-sm"
                >
                  <p className="whitespace-pre-wrap break-words text-foreground">{note.body}</p>
                  <p className="mt-2 text-xs text-muted-foreground">
                    <span>{authorLabel}</span>
                    {' · '}
                    <span title={formatDateTime(note.createdAt)}>
                      {formatDateTime(note.createdAt)}
                    </span>
                  </p>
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
    </div>
  );
}
