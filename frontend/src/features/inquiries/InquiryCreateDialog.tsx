import { zodResolver } from '@hookform/resolvers/zod';
import { useQueryClient } from '@tanstack/react-query';
import { useEffect, useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { FormField } from '@/components/kit/FormField';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { showToast } from '@/components/kit/toast-store';
import { Button } from '@/components/ui/button';
import {
  Dialog,
  DialogContent,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '@/components/ui/dialog';
import { Input } from '@/components/ui/input';
import { NativeSelect } from '@/components/ui/native-select';
import { useAccess } from '@/features/access/useAccess';
import { useAuth } from '@/features/auth/useAuth';
import { BusinessPicker } from '@/features/businesses/BusinessPicker';
import type { InquiryResponseDTO } from '@/features/inquiries/inquiries-api';
import { INQUIRY_QUERY_TYPE_CODE } from '@/features/inquiries/inquiry-constants';
import {
  createInquiryFormSchema,
  type CreateInquiryFormValues,
} from '@/features/inquiries/inquiry-form-schema';
import { useInquiryMutations } from '@/features/inquiries/useInquiries';
import { useMasterItemsQuery } from '@/features/master/useMaster';
import { ApiProblemError, applyProblemFieldErrors } from '@/lib/problem';
import { queryKeys } from '@/lib/query-keys';
import { cn } from '@/lib/utils';

const CREATE_INQUIRY_FORM_FIELDS = new Set([
  'requesterName',
  'requesterEmail',
  'requesterPhone',
  'companyName',
  'businessId',
  'queryTypeItemId',
  'subject',
  'message',
]);

/**
 * Props for InquiryCreateDialog.
 */
export interface InquiryCreateDialogProps {
  open: boolean;
  onOpenChange: (nextOpen: boolean) => void;
  onCreated: (createdInquiry: InquiryResponseDTO) => void | Promise<void>;
}

/**
 * Accessible modal dialog for creating a manual inquiry via POST /api/v1/inquiries.
 * Preserves typed inputs on error and refreshes master lists on INQUIRY_MASTER_ITEM_INVALID.
 */
export function InquiryCreateDialog({ open, onOpenChange, onCreated }: InquiryCreateDialogProps) {
  const { t: translate } = useTranslation();
  const queryClient = useQueryClient();
  const { tenant } = useAuth();
  const businessAccess = useAccess('BUSINESSES');
  const { create } = useInquiryMutations();
  const [serverError, setServerError] = useState<unknown>(null);

  const queryTypesQuery = useMasterItemsQuery(INQUIRY_QUERY_TYPE_CODE, true, open);
  const queryTypeItems = queryTypesQuery.data ?? [];

  const form = useForm<CreateInquiryFormValues>({
    resolver: zodResolver(createInquiryFormSchema(translate)),
    defaultValues: {
      requesterName: '',
      requesterEmail: '',
      requesterPhone: '',
      companyName: '',
      businessId: '',
      queryTypeItemId: '',
      subject: '',
      message: '',
    },
  });

  useEffect(() => {
    if (!open) {
      setServerError(null);
      form.reset({
        requesterName: '',
        requesterEmail: '',
        requesterPhone: '',
        companyName: '',
        businessId: '',
        queryTypeItemId: '',
        subject: '',
        message: '',
      });
    }
  }, [open, form]);

  async function handleCreateSubmit(values: CreateInquiryFormValues): Promise<void> {
    setServerError(null);
    try {
      const createdInquiry = await create.mutateAsync({
        requesterName: values.requesterName.trim(),
        requesterEmail: values.requesterEmail.trim(),
        requesterPhone: values.requesterPhone.trim() || undefined,
        companyName: values.companyName.trim() || undefined,
        businessId: values.businessId || undefined,
        queryTypeItemId: values.queryTypeItemId,
        subject: values.subject.trim(),
        message: values.message.trim(),
      });
      showToast({ title: translate('inquiries.createdToast'), variant: 'success' });
      onOpenChange(false);
      await onCreated(createdInquiry);
    } catch (error) {
      setServerError(error);
      applyProblemFieldErrors(error, form.setError, CREATE_INQUIRY_FORM_FIELDS);
      if (
        error instanceof ApiProblemError &&
        error.code === 'INQUIRY_MASTER_ITEM_INVALID' &&
        tenant?.id
      ) {
        await queryClient.invalidateQueries({
          queryKey: queryKeys.masterItemsTypeScope(tenant.id, INQUIRY_QUERY_TYPE_CODE),
        });
      }
    }
  }

  return (
    <Dialog open={open} onOpenChange={onOpenChange}>
      <DialogContent className="max-h-[90vh] overflow-y-auto sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle>{translate('inquiries.form.createTitle')}</DialogTitle>
        </DialogHeader>

        <form onSubmit={form.handleSubmit(handleCreateSubmit)} noValidate className="space-y-4">
          {serverError ? <ProblemAlert error={serverError} /> : null}

          <div className="grid gap-4 sm:grid-cols-2">
            <FormField
              label={translate('inquiries.form.requesterNameLabel')}
              error={form.formState.errors.requesterName?.message}
              required
            >
              {(controlProps) => (
                <Input {...controlProps} type="text" {...form.register('requesterName')} />
              )}
            </FormField>

            <FormField
              label={translate('inquiries.form.requesterEmailLabel')}
              error={form.formState.errors.requesterEmail?.message}
              required
            >
              {(controlProps) => (
                <Input {...controlProps} type="email" {...form.register('requesterEmail')} />
              )}
            </FormField>

            <FormField
              label={translate('inquiries.form.requesterPhoneLabel')}
              error={form.formState.errors.requesterPhone?.message}
            >
              {(controlProps) => (
                <Input {...controlProps} type="tel" {...form.register('requesterPhone')} />
              )}
            </FormField>

            <FormField
              label={translate('inquiries.form.companyNameLabel')}
              error={form.formState.errors.companyName?.message}
            >
              {(controlProps) => (
                <Input {...controlProps} type="text" {...form.register('companyName')} />
              )}
            </FormField>

            <FormField
              label={translate('inquiries.form.queryTypeLabel')}
              error={form.formState.errors.queryTypeItemId?.message}
              required
              className="sm:col-span-2"
            >
              {(controlProps) => (
                <NativeSelect
                  {...controlProps}
                  aria-busy={queryTypesQuery.isLoading}
                  {...form.register('queryTypeItemId')}
                >
                  <option value="">{translate('inquiries.form.chooseQueryType')}</option>
                  {queryTypeItems.map((queryTypeItem) => (
                    <option key={queryTypeItem.id} value={queryTypeItem.id}>
                      {queryTypeItem.label}
                    </option>
                  ))}
                </NativeSelect>
              )}
            </FormField>

            {businessAccess.canRead ? (
              <FormField
                label={translate('inquiries.form.businessLabel')}
                error={form.formState.errors.businessId?.message}
                className="sm:col-span-2"
              >
                {(controlProps) => (
                  <Controller
                    control={form.control}
                    name="businessId"
                    render={({ field }) => (
                      <BusinessPicker
                        id={controlProps.id}
                        value={field.value}
                        onChange={field.onChange}
                        activeOnly={true}
                        emptyOptionLabel={translate('inquiries.form.noBusinessOption')}
                        selectAriaLabel={translate('inquiries.form.businessLabel')}
                        aria-invalid={controlProps['aria-invalid']}
                        aria-describedby={controlProps['aria-describedby']}
                      />
                    )}
                  />
                )}
              </FormField>
            ) : null}

            <FormField
              label={translate('inquiries.form.subjectLabel')}
              error={form.formState.errors.subject?.message}
              required
              className="sm:col-span-2"
            >
              {(controlProps) => (
                <Input {...controlProps} type="text" {...form.register('subject')} />
              )}
            </FormField>

            <FormField
              label={translate('inquiries.form.messageLabel')}
              error={form.formState.errors.message?.message}
              required
              className="sm:col-span-2"
            >
              {(controlProps) => (
                <textarea
                  {...controlProps}
                  rows={4}
                  className={cn(
                    'w-full rounded-md border border-input bg-surface px-3 py-2 text-sm text-foreground shadow-xs placeholder:text-muted-foreground focus-visible:outline-2 focus-visible:outline-offset-1 focus-visible:outline-ring disabled:cursor-not-allowed disabled:opacity-50',
                    controlProps['aria-invalid'] && 'border-destructive',
                  )}
                  {...form.register('message')}
                />
              )}
            </FormField>
          </div>

          <DialogFooter>
            <Button
              type="button"
              variant="outline"
              disabled={create.isPending}
              onClick={() => onOpenChange(false)}
            >
              {translate('common.cancel')}
            </Button>
            <Button type="submit" disabled={create.isPending}>
              {create.isPending
                ? translate('inquiries.form.creating')
                : translate('inquiries.form.createSubmit')}
            </Button>
          </DialogFooter>
        </form>
      </DialogContent>
    </Dialog>
  );
}
