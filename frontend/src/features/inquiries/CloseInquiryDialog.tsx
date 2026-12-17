import { zodResolver } from '@hookform/resolvers/zod';
import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { FormField } from '@/components/kit/FormField';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { showToast } from '@/components/kit/toast-store';
import { Button } from '@/components/ui/button';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';
import type { InquiryResponseDTO } from '@/features/inquiries/inquiries-api';
import {
  createCloseInquiryFormSchema,
  type CloseInquiryFormValues,
} from '@/features/inquiries/inquiry-form-schema';
import { useInquiryMutations } from '@/features/inquiries/useInquiries';
import { ApiProblemError, applyProblemFieldErrors } from '@/lib/problem';
import { cn } from '@/lib/utils';

const CLOSE_FORM_FIELDS = new Set(['reason']);

/**
 * Props for CloseInquiryDialog.
 */
export interface CloseInquiryDialogProps {
  open: boolean;
  onOpenChange: (nextOpen: boolean) => void;
  inquiry: InquiryResponseDTO;
  onClosedConflictOrSuccess: () => Promise<void>;
}

/**
 * Modal confirmation dialog to finalize and close an inquiry with a required 1..500 character reason.
 */
export function CloseInquiryDialog({
  open,
  onOpenChange,
  inquiry,
  onClosedConflictOrSuccess,
}: CloseInquiryDialogProps) {
  const { t: translate } = useTranslation();
  const { close } = useInquiryMutations();
  const [serverError, setServerError] = useState<unknown>(null);

  const form = useForm<CloseInquiryFormValues>({
    resolver: zodResolver(createCloseInquiryFormSchema(translate)),
    defaultValues: { reason: '' },
  });

  useEffect(() => {
    if (!open) {
      setServerError(null);
      form.reset({ reason: '' });
    }
  }, [open, form]);

  async function handleCloseSubmit(values: CloseInquiryFormValues): Promise<void> {
    setServerError(null);
    try {
      await close.mutateAsync({
        inquiryId: inquiry.id,
        payload: {
          reason: values.reason.trim(),
          version: inquiry.version,
        },
      });
      showToast({ title: translate('inquiries.closedToast'), variant: 'success' });
      onOpenChange(false);
    } catch (error) {
      if (
        error instanceof ApiProblemError &&
        (error.code === 'INQUIRY_CLOSED' || error.code === 'ENGAGEMENT_PARENT_CLOSED')
      ) {
        onOpenChange(false);
        await onClosedConflictOrSuccess();
        return;
      }
      setServerError(error);
      applyProblemFieldErrors(error, form.setError, CLOSE_FORM_FIELDS);
    }
  }

  const isVersionConflict =
    serverError instanceof ApiProblemError && serverError.code === 'INQUIRY_VERSION_CONFLICT';

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>
            {translate('inquiries.detail.closeDialogTitle', { number: inquiry.number })}
          </DialogTitle>
          <DialogDescription>
            {translate('inquiries.detail.closeDialogDescription')}
          </DialogDescription>
        </DialogHeader>

        <form onSubmit={form.handleSubmit(handleCloseSubmit)} noValidate className="space-y-4">
          {serverError ? (
            <div className="space-y-2">
              <ProblemAlert error={serverError} />
              {isVersionConflict ? (
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={async () => {
                    setServerError(null);
                    await onClosedConflictOrSuccess();
                  }}
                >
                  {translate('inquiries.reloadButton')}
                </Button>
              ) : null}
            </div>
          ) : null}

          <FormField
            label={translate('inquiries.detail.closeReasonLabel')}
            error={form.formState.errors.reason?.message}
            required
          >
            {(controlProps) => (
              <textarea
                {...controlProps}
                rows={3}
                className={cn(
                  'w-full rounded-md border border-input bg-surface px-3 py-2 text-sm text-foreground shadow-xs placeholder:text-muted-foreground focus-visible:outline-2 focus-visible:outline-offset-1 focus-visible:outline-ring disabled:cursor-not-allowed disabled:opacity-50',
                  controlProps['aria-invalid'] && 'border-destructive',
                )}
                {...form.register('reason')}
              />
            )}
          </FormField>

          <DialogFooter>
            <Button
              type="button"
              variant="outline"
              disabled={close.isPending}
              onClick={() => onOpenChange(false)}
            >
              {translate('common.cancel')}
            </Button>
            <Button type="submit" variant="destructive" disabled={close.isPending}>
              {close.isPending
                ? translate('inquiries.detail.closing')
                : translate('inquiries.detail.closeConfirmButton')}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
