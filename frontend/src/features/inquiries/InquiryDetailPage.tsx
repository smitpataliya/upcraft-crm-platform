import { zodResolver } from '@hookform/resolvers/zod';
import { useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from '@tanstack/react-router';
import { Ban } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { Controller, useForm } from 'react-hook-form';
import { useTranslation } from 'react-i18next';
import { NotFoundPage } from '@/app/NotFoundPage';
import { FormField } from '@/components/kit/FormField';
import { PageHeader } from '@/components/kit/PageHeader';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { showToast } from '@/components/kit/toast-store';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { NativeSelect } from '@/components/ui/native-select';
import { Skeleton } from '@/components/ui/skeleton';
import { useAccess } from '@/features/access/useAccess';
import { useAuth } from '@/features/auth/useAuth';
import { BusinessPicker } from '@/features/businesses/BusinessPicker';
import { EngagementPanel } from '@/features/engagement/EngagementPanel';
import { INQUIRY_QUERY_TYPE_CODE } from '@/features/inquiries/inquiry-constants';
import {
  createEditInquiryFormSchema,
  type EditInquiryFormValues,
} from '@/features/inquiries/inquiry-form-schema';
import { InquiryStatusBadge } from '@/features/inquiries/InquiryStatusBadge';
import { InquiryWorkflowActions } from '@/features/inquiries/InquiryWorkflowActions';
import { useInquiryDetailQuery, useInquiryMutations } from '@/features/inquiries/useInquiries';
import { useMasterItemsQuery } from '@/features/master/useMaster';
import { formatDateTime } from '@/lib/format-date';
import { ApiProblemError, applyProblemFieldErrors } from '@/lib/problem';
import { queryKeys } from '@/lib/query-keys';

const EDIT_INQUIRY_FORM_FIELDS = new Set(['businessId', 'queryTypeItemId', 'companyName']);

/**
 * Inquiry detail screen displaying read-only requester details, a Closed banner when finalized,
 * and write-gated editing for business link, query type, and company name.
 */
export function InquiryDetailPage() {
  const { t: translate } = useTranslation();
  const queryClient = useQueryClient();
  const { inquiryId } = useParams({ strict: false }) as { inquiryId: string };
  const { tenant } = useAuth();
  const inquiriesAccess = useAccess('INQUIRIES');
  const businessAccess = useAccess('BUSINESSES');

  const inquiryQuery = useInquiryDetailQuery(inquiryId);
  const { update } = useInquiryMutations();
  const [editError, setEditError] = useState<unknown>(null);

  const inquiry = inquiryQuery.data;
  const isClosed = Boolean(
    inquiry && (inquiry.status.category?.toUpperCase() === 'CLOSED' || inquiry.closedAt),
  );
  const canEdit = Boolean(inquiry && inquiriesAccess.canWrite && !isClosed);

  const queryTypesQuery = useMasterItemsQuery(INQUIRY_QUERY_TYPE_CODE, true, canEdit);
  const activeQueryTypes = queryTypesQuery.data ?? [];

  const editForm = useForm<EditInquiryFormValues>({
    resolver: zodResolver(createEditInquiryFormSchema(translate)),
    defaultValues: {
      businessId: '',
      queryTypeItemId: '',
      companyName: '',
    },
  });

  const isVersionConflict =
    editError instanceof ApiProblemError && editError.code === 'INQUIRY_VERSION_CONFLICT';
  const lastSyncedVersionKeyRef = useRef<string | null>(null);

  useEffect(() => {
    if (!inquiry || isVersionConflict) {
      return;
    }
    const nextVersionKey = `${inquiry.id}:${inquiry.version}`;
    if (lastSyncedVersionKeyRef.current === nextVersionKey) {
      return;
    }
    lastSyncedVersionKeyRef.current = nextVersionKey;
    editForm.reset({
      businessId: inquiry.businessId ?? '',
      queryTypeItemId: inquiry.queryType.id,
      companyName: inquiry.companyName ?? '',
    });
  }, [inquiry, isVersionConflict, editForm]);

  if (inquiryQuery.isLoading) {
    return (
      <div aria-busy="true" aria-label={translate('common.loading')} className="space-y-4">
        <Skeleton className="h-10 w-64" />
        <Skeleton className="h-48 w-full" />
      </div>
    );
  }

  if (inquiryQuery.error) {
    if (inquiryQuery.error instanceof ApiProblemError && inquiryQuery.error.status === 404) {
      return <NotFoundPage />;
    }
    return (
      <div className="space-y-3">
        <ProblemAlert error={inquiryQuery.error} />
        <Button
          type="button"
          variant="outline"
          size="sm"
          onClick={() => void inquiryQuery.refetch()}
        >
          {translate('common.retry')}
        </Button>
      </div>
    );
  }

  if (!inquiry) {
    return null;
  }

  const queryTypeOptions = activeQueryTypes.some((item) => item.id === inquiry.queryType.id)
    ? activeQueryTypes
    : [
        {
          id: inquiry.queryType.id,
          code: inquiry.queryType.code,
          label: inquiry.queryType.label,
        },
        ...activeQueryTypes,
      ];

  async function handleEditSubmit(values: EditInquiryFormValues): Promise<void> {
    if (!inquiry) {
      return;
    }
    setEditError(null);
    try {
      const updatedInquiry = await update.mutateAsync({
        inquiryId: inquiry.id,
        payload: {
          businessId: values.businessId || undefined,
          queryTypeItemId: values.queryTypeItemId,
          companyName: values.companyName.trim() || undefined,
          version: inquiry.version,
        },
      });
      lastSyncedVersionKeyRef.current = `${updatedInquiry.id}:${updatedInquiry.version}`;
      editForm.reset({
        businessId: updatedInquiry.businessId ?? '',
        queryTypeItemId: updatedInquiry.queryType.id,
        companyName: updatedInquiry.companyName ?? '',
      });
      showToast({ title: translate('inquiries.updatedToast'), variant: 'success' });
    } catch (error) {
      if (
        error instanceof ApiProblemError &&
        (error.code === 'INQUIRY_CLOSED' || error.code === 'ENGAGEMENT_PARENT_CLOSED')
      ) {
        setEditError(null);
        await inquiryQuery.refetch();
        return;
      }
      setEditError(error);
      applyProblemFieldErrors(error, editForm.setError, EDIT_INQUIRY_FORM_FIELDS);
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

  async function handleReloadAfterConflict(): Promise<void> {
    setEditError(null);
    const refreshedResult = await inquiryQuery.refetch();
    const refreshedInquiry = refreshedResult.data;
    if (refreshedInquiry) {
      lastSyncedVersionKeyRef.current = `${refreshedInquiry.id}:${refreshedInquiry.version}`;
      editForm.reset({
        businessId: refreshedInquiry.businessId ?? '',
        queryTypeItemId: refreshedInquiry.queryType.id,
        companyName: refreshedInquiry.companyName ?? '',
      });
    }
  }

  return (
    <div className="space-y-6">
      <PageHeader
        breadcrumbs={[
          { label: translate('inquiries.title'), to: '/inquiries' },
          { label: inquiry.number },
        ]}
        title={`${inquiry.number} — ${inquiry.subject}`}
        subtitle={inquiry.queryType.label}
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <InquiryStatusBadge status={inquiry.status} />
            <Button asChild variant="outline" size="sm">
              <Link to="/inquiries">{translate('inquiries.backToList')}</Link>
            </Button>
          </div>
        }
      />

      {isClosed ? (
        <div
          role="region"
          aria-label={translate('inquiries.detail.closedBannerTitle')}
          className="flex items-start gap-3 rounded-lg border border-border bg-surface-subtle p-4"
        >
          <Ban className="mt-0.5 h-5 w-5 shrink-0 text-muted-foreground" aria-hidden="true" />
          <div className="space-y-1 text-sm">
            <p className="font-semibold text-foreground">
              {translate('inquiries.detail.closedBannerTitle')}
            </p>
            {inquiry.closedReason ? (
              <p className="text-foreground">
                {translate('inquiries.detail.closedReasonLabel', {
                  reason: inquiry.closedReason,
                })}
              </p>
            ) : null}
            {inquiry.closedAt ? (
              <p className="text-xs text-muted-foreground">
                {translate('inquiries.detail.closedAtLabel', {
                  date: formatDateTime(inquiry.closedAt),
                })}
              </p>
            ) : null}
          </div>
        </div>
      ) : null}

      <p className="sr-only" aria-live="polite">
        {translate('inquiries.detail.statusLiveAnnouncement', {
          status: inquiry.status.label,
        })}
      </p>

      {canEdit ? (
        <InquiryWorkflowActions
          inquiry={inquiry}
          onRefreshInquiry={async () => {
            await inquiryQuery.refetch();
          }}
        />
      ) : null}

      <div className="grid gap-6 lg:grid-cols-3">
        <Card className="lg:col-span-2">
          <CardHeader>
            <CardTitle>{translate('inquiries.detail.detailsHeading')}</CardTitle>
          </CardHeader>
          <CardContent className="space-y-4">
            <dl className="grid gap-4 text-sm sm:grid-cols-2">
              <div>
                <dt className="text-xs font-medium text-muted-foreground">
                  {translate('inquiries.detail.requesterName')}
                </dt>
                <dd className="mt-0.5 font-medium text-foreground">{inquiry.requesterName}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-muted-foreground">
                  {translate('inquiries.detail.requesterEmail')}
                </dt>
                <dd className="mt-0.5 break-all text-foreground">{inquiry.requesterEmail}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-muted-foreground">
                  {translate('inquiries.detail.requesterPhone')}
                </dt>
                <dd className="mt-0.5 text-foreground">{inquiry.requesterPhone || '—'}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-muted-foreground">
                  {translate('inquiries.detail.companyName')}
                </dt>
                <dd className="mt-0.5 text-foreground">{inquiry.companyName || '—'}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-muted-foreground">
                  {translate('inquiries.detail.linkedBusiness')}
                </dt>
                <dd className="mt-0.5 text-foreground">
                  {inquiry.businessId && inquiry.businessName ? (
                    businessAccess.canRead ? (
                      <Link
                        to="/businesses/$businessId"
                        params={{ businessId: inquiry.businessId }}
                        className="font-medium text-primary hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring"
                      >
                        {inquiry.businessName}
                      </Link>
                    ) : (
                      <span>{inquiry.businessName}</span>
                    )
                  ) : (
                    <span className="text-muted-foreground">—</span>
                  )}
                </dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-muted-foreground">
                  {translate('inquiries.detail.source')}
                </dt>
                <dd className="mt-0.5 text-foreground">{inquiry.source}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-muted-foreground">
                  {translate('inquiries.detail.createdAt')}
                </dt>
                <dd className="mt-0.5 text-foreground">{formatDateTime(inquiry.createdAt)}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-muted-foreground">
                  {translate('inquiries.detail.updatedAt')}
                </dt>
                <dd className="mt-0.5 text-foreground">{formatDateTime(inquiry.updatedAt)}</dd>
              </div>
            </dl>

            <div className="space-y-1 border-t border-border pt-4">
              <p className="text-xs font-medium text-muted-foreground">
                {translate('inquiries.detail.subject')}
              </p>
              <p className="text-sm font-medium text-foreground">{inquiry.subject}</p>
            </div>

            <div className="space-y-1">
              <p className="text-xs font-medium text-muted-foreground">
                {translate('inquiries.detail.message')}
              </p>
              <p className="whitespace-pre-wrap break-words rounded-md border border-border bg-surface-subtle p-3 text-sm text-foreground">
                {inquiry.message}
              </p>
            </div>
          </CardContent>
        </Card>

        {canEdit ? (
          <Card>
            <CardHeader>
              <CardTitle>{translate('inquiries.detail.editHeading')}</CardTitle>
            </CardHeader>
            <CardContent>
              <form
                onSubmit={editForm.handleSubmit(handleEditSubmit)}
                noValidate
                className="space-y-4"
              >
                {editError ? (
                  <div className="space-y-2">
                    <ProblemAlert error={editError} />
                    {isVersionConflict ? (
                      <Button
                        type="button"
                        variant="outline"
                        size="sm"
                        onClick={() => void handleReloadAfterConflict()}
                      >
                        {translate('inquiries.reloadButton')}
                      </Button>
                    ) : null}
                  </div>
                ) : null}

                <FormField
                  label={translate('inquiries.form.queryTypeLabel')}
                  error={editForm.formState.errors.queryTypeItemId?.message}
                  required
                >
                  {(controlProps) => (
                    <NativeSelect
                      {...controlProps}
                      aria-busy={queryTypesQuery.isLoading}
                      {...editForm.register('queryTypeItemId')}
                    >
                      {queryTypeOptions.map((queryTypeItem) => (
                        <option key={queryTypeItem.id} value={queryTypeItem.id}>
                          {queryTypeItem.label}
                        </option>
                      ))}
                    </NativeSelect>
                  )}
                </FormField>

                <FormField
                  label={translate('inquiries.form.companyNameLabel')}
                  error={editForm.formState.errors.companyName?.message}
                >
                  {(controlProps) => (
                    <Input {...controlProps} type="text" {...editForm.register('companyName')} />
                  )}
                </FormField>

                {businessAccess.canRead ? (
                  <FormField
                    label={translate('inquiries.form.businessLabel')}
                    error={editForm.formState.errors.businessId?.message}
                  >
                    {(controlProps) => (
                      <Controller
                        control={editForm.control}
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

                <Button type="submit" disabled={!editForm.formState.isDirty || update.isPending}>
                  {update.isPending ? translate('common.loading') : translate('common.saveChanges')}
                </Button>
              </form>
            </CardContent>
          </Card>
        ) : null}
      </div>

      <EngagementPanel
        basePath={`/inquiries/${inquiry.id}`}
        permissions={{ canWrite: inquiriesAccess.canWrite }}
        isParentClosed={isClosed}
        onParentClosed={async () => {
          await inquiryQuery.refetch();
        }}
      />
    </div>
  );
}
