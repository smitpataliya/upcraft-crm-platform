import { Link, useNavigate, useParams } from '@tanstack/react-router';
import {
  AlertTriangle,
  ArrowLeft,
  Building2,
  CheckCircle2,
  ExternalLink,
  PauseCircle,
  Pencil,
  Plus,
  Trash2,
  Users,
} from 'lucide-react';
import { useId, useRef, useState, type KeyboardEvent } from 'react';
import { useTranslation } from 'react-i18next';
import { ConfirmDialog } from '@/components/kit/ConfirmDialog';
import { createDataTableColumnHelper } from '@/components/kit/data-table-utils';
import { DataTable } from '@/components/kit/DataTable';
import { EmptyState } from '@/components/kit/EmptyState';
import { PageHeader } from '@/components/kit/PageHeader';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { StatusBadge } from '@/components/kit/StatusBadge';
import { showToast } from '@/components/kit/toast-store';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Skeleton } from '@/components/ui/skeleton';
import { useAccess } from '@/features/access/useAccess';
import { BusinessFormDialog } from '@/features/businesses/BusinessFormDialog';
import {
  useBusinessDetailQuery,
  useBusinessMutations,
  useBusinessSummaryQuery,
} from '@/features/businesses/useBusinesses';
import { ContactFormDialog } from '@/features/contacts/ContactFormDialog';
import type { ContactResponseDTO } from '@/features/contacts/contacts-api';
import { useBusinessContactsQuery, useContactMutations } from '@/features/contacts/useContacts';
import { ApiProblemError } from '@/lib/problem';
import { toSafeHttpUrl } from '@/lib/safe-url';
import { cn } from '@/lib/utils';

type DetailTab = 'overview' | 'contacts';

const contactColumnHelper = createDataTableColumnHelper<ContactResponseDTO>();

/**
 * Renders a safe external http/https link, or plain text when the stored URL uses an unsafe scheme (BC-17).
 */
function SafeExternalUrlValue({
  rawUrl,
  emptyText,
}: {
  rawUrl: string | null | undefined;
  emptyText: string;
}) {
  if (!rawUrl) {
    return <span className="text-muted-foreground">{emptyText}</span>;
  }
  const safeHref = toSafeHttpUrl(rawUrl);
  if (!safeHref) {
    return <span className="break-all text-foreground">{rawUrl}</span>;
  }
  return (
    <a
      href={safeHref}
      target="_blank"
      rel="noopener noreferrer"
      className="inline-flex items-center gap-1 break-all text-primary hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring"
    >
      <span>{rawUrl}</span>
      <ExternalLink className="h-3.5 w-3.5 shrink-0" aria-hidden="true" />
    </a>
  );
}

/**
 * CRM Business detail screen with Overview and Contacts tabs.
 * Overview requires BUSINESSES read; Contacts tab requires CONTACTS read and gates write actions by CONTACTS write.
 */
export function BusinessDetailPage() {
  const { t: translate } = useTranslation();
  const navigate = useNavigate();
  const { businessId } = useParams({ strict: false }) as { businessId: string };
  const businessAccess = useAccess('BUSINESSES');
  const contactAccess = useAccess('CONTACTS');

  const businessQuery = useBusinessDetailQuery(businessId);
  const summaryQuery = useBusinessSummaryQuery(businessId);
  const businessContactsQuery = useBusinessContactsQuery(businessId, contactAccess.canRead);
  const { deactivate, activate, remove: removeBusiness } = useBusinessMutations();
  const { remove: removeContact } = useContactMutations();

  const [activeTab, setActiveTab] = useState<DetailTab>('overview');
  const tabBaseId = useId();
  const overviewTabRef = useRef<HTMLButtonElement | null>(null);
  const contactsTabRef = useRef<HTMLButtonElement | null>(null);
  const [editBusinessOpen, setEditBusinessOpen] = useState(false);
  const [deactivateConfirmOpen, setDeactivateConfirmOpen] = useState(false);
  const [deleteBusinessConfirmOpen, setDeleteBusinessConfirmOpen] = useState(false);

  const [addContactOpen, setAddContactOpen] = useState(false);
  const [editingContactId, setEditingContactId] = useState<string | null>(null);
  const [contactToDelete, setContactToDelete] = useState<ContactResponseDTO | null>(null);
  const [actionError, setActionError] = useState<unknown>(null);

  if (businessQuery.isLoading) {
    return (
      <div aria-busy="true" aria-label={translate('common.loading')} className="space-y-4">
        <Skeleton className="h-10 w-64" />
        <Skeleton className="h-48 w-full" />
      </div>
    );
  }

  if (businessQuery.error) {
    const isNotFound =
      businessQuery.error instanceof ApiProblemError && businessQuery.error.status === 404;
    if (isNotFound) {
      return (
        <EmptyState
          icon={Building2}
          title={translate('businesses.notFoundTitle')}
          description={translate('businesses.notFoundDescription')}
          action={
            <Button asChild variant="outline">
              <Link to="/businesses">{translate('businesses.backToList')}</Link>
            </Button>
          }
        />
      );
    }
    return (
      <div className="space-y-3">
        <ProblemAlert error={businessQuery.error} />
        <Button
          type="button"
          variant="outline"
          size="sm"
          onClick={() => void businessQuery.refetch()}
        >
          {translate('common.retry')}
        </Button>
      </div>
    );
  }

  const business = businessQuery.data;
  if (!business) {
    return null;
  }

  const contactCount = summaryQuery.data?.contactCount ?? businessContactsQuery.data?.length ?? 0;
  // The edit dialog reads the live row, not the row captured on click, so after a version
  // conflict refetch it holds the current `version` and the next save can succeed.
  const editingContact =
    businessContactsQuery.data?.find((contactRow) => contactRow.id === editingContactId) ?? null;

  async function handleActivate(): Promise<void> {
    if (!business) {
      return;
    }
    setActionError(null);
    try {
      await activate.mutateAsync(business.id);
      showToast({ title: translate('businesses.activatedToast'), variant: 'success' });
    } catch (error) {
      setActionError(error);
    }
  }

  async function handleConfirmDeactivate(): Promise<void> {
    if (!business) {
      return;
    }
    setActionError(null);
    try {
      await deactivate.mutateAsync(business.id);
      showToast({ title: translate('businesses.deactivatedToast'), variant: 'success' });
      setDeactivateConfirmOpen(false);
    } catch (error) {
      setActionError(error);
      setDeactivateConfirmOpen(false);
    }
  }

  async function handleConfirmDeleteBusiness(): Promise<void> {
    if (!business) {
      return;
    }
    setActionError(null);
    try {
      await removeBusiness.mutateAsync(business.id);
      showToast({ title: translate('businesses.deletedToast'), variant: 'success' });
      setDeleteBusinessConfirmOpen(false);
      await navigate({ to: '/businesses' });
    } catch (error) {
      setActionError(error);
      setDeleteBusinessConfirmOpen(false);
    }
  }

  async function handleConfirmDeleteContact(): Promise<void> {
    if (!contactToDelete) {
      return;
    }
    setActionError(null);
    try {
      await removeContact.mutateAsync({
        contactId: contactToDelete.id,
        businessId: contactToDelete.businessId,
      });
      showToast({ title: translate('contacts.deletedToast'), variant: 'success' });
      setContactToDelete(null);
    } catch (error) {
      setActionError(error);
      setContactToDelete(null);
    }
  }

  const contactColumns = contactColumnHelper.columns([
    contactColumnHelper.accessor('fullName', {
      header: translate('contacts.columns.fullName'),
      cell: (info) => <span className="font-medium text-foreground">{info.getValue()}</span>,
    }),
    contactColumnHelper.accessor('title', {
      header: translate('contacts.columns.title'),
    }),
    contactColumnHelper.accessor((row) => row.email ?? '', {
      id: 'email',
      header: translate('contacts.columns.email'),
      cell: ({ row }) => row.original.email || <span className="text-muted-foreground">—</span>,
    }),
    contactColumnHelper.accessor((row) => row.phone ?? '', {
      id: 'phone',
      header: translate('contacts.columns.phone'),
      cell: ({ row }) => row.original.phone || <span className="text-muted-foreground">—</span>,
    }),
    contactColumnHelper.accessor((row) => row.linkedinUrl ?? '', {
      id: 'linkedinUrl',
      header: translate('contacts.form.linkedinLabel'),
      cell: ({ row }) => <SafeExternalUrlValue rawUrl={row.original.linkedinUrl} emptyText="—" />,
    }),
    contactColumnHelper.accessor('active', {
      header: translate('contacts.columns.status'),
      cell: ({ row }) => (
        <div className="flex flex-wrap items-center gap-1.5">
          <StatusBadge
            tone={row.original.active ? 'success' : 'neutral'}
            label={translate(
              row.original.active ? 'contacts.statusActive' : 'contacts.statusInactive',
            )}
          />
          {row.original.emailUnsubscribed ? (
            <Badge variant="warning">{translate('contacts.unsubscribedBadge')}</Badge>
          ) : null}
        </div>
      ),
    }),
    contactColumnHelper.display({
      id: 'actions',
      header: translate('common.actions'),
      cell: ({ row }) => {
        if (!contactAccess.canWrite) {
          return null;
        }
        const contact = row.original;
        return (
          <div className="flex flex-wrap items-center gap-1.5">
            <Button
              type="button"
              variant="outline"
              size="sm"
              aria-label={`${translate('contacts.editButton')}: ${contact.fullName}`}
              onClick={() => setEditingContactId(contact.id)}
            >
              <Pencil className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{translate('contacts.editButton')}</span>
            </Button>
            <Button
              type="button"
              variant="outline"
              size="sm"
              aria-label={`${translate('contacts.deleteButton')}: ${contact.fullName}`}
              onClick={() => setContactToDelete(contact)}
            >
              <Trash2 className="h-3.5 w-3.5" aria-hidden="true" />
              <span>{translate('contacts.deleteButton')}</span>
            </Button>
          </div>
        );
      },
    }),
  ]);

  const emptyValue = translate('businesses.overview.emptyValue');
  const formattedAddress = [business.addressLine, business.city, business.state, business.country]
    .filter(Boolean)
    .join(', ');

  const overviewTabId = `${tabBaseId}-tab-overview`;
  const overviewPanelId = `${tabBaseId}-panel-overview`;
  const contactsTabId = `${tabBaseId}-tab-contacts`;
  const contactsPanelId = `${tabBaseId}-panel-contacts`;
  const loadedContacts = businessContactsQuery.data ?? [];
  const showContactsCapNotice = Boolean(
    summaryQuery.data &&
    !businessContactsQuery.isLoading &&
    !businessContactsQuery.isFetching &&
    !summaryQuery.isFetching &&
    summaryQuery.data.contactCount > loadedContacts.length,
  );

  /**
   * Implements WAI-ARIA Left/Right/Home/End keyboard navigation across visible detail tabs.
   */
  function handleTabKeyDown(event: KeyboardEvent<HTMLButtonElement>): void {
    const availableTabs: DetailTab[] = contactAccess.canRead
      ? ['overview', 'contacts']
      : ['overview'];
    const currentIndex = availableTabs.indexOf(activeTab);
    let nextTab: DetailTab | null = null;

    if (event.key === 'ArrowRight') {
      nextTab = availableTabs[(currentIndex + 1) % availableTabs.length] ?? null;
    } else if (event.key === 'ArrowLeft') {
      nextTab =
        availableTabs[(currentIndex - 1 + availableTabs.length) % availableTabs.length] ?? null;
    } else if (event.key === 'Home') {
      nextTab = availableTabs[0] ?? null;
    } else if (event.key === 'End') {
      nextTab = availableTabs[availableTabs.length - 1] ?? null;
    }

    if (!nextTab) {
      return;
    }
    event.preventDefault();
    setActiveTab(nextTab);
    if (nextTab === 'overview') {
      overviewTabRef.current?.focus();
    } else {
      contactsTabRef.current?.focus();
    }
  }

  return (
    <div className="space-y-6">
      <PageHeader
        title={business.name}
        subtitle={business.industry || undefined}
        breadcrumbs={[
          { label: translate('businesses.title'), to: '/businesses' },
          { label: business.name },
        ]}
        actions={
          <div className="flex flex-wrap items-center gap-2">
            <StatusBadge
              tone={business.active ? 'success' : 'neutral'}
              label={translate(
                business.active ? 'businesses.statusActive' : 'businesses.statusInactive',
              )}
            />
            {businessAccess.canWrite ? (
              <>
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => setEditBusinessOpen(true)}
                >
                  <Pencil className="h-4 w-4" aria-hidden="true" />
                  <span>{translate('businesses.editButton')}</span>
                </Button>
                {business.active ? (
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    onClick={() => setDeactivateConfirmOpen(true)}
                  >
                    <PauseCircle className="h-4 w-4" aria-hidden="true" />
                    <span>{translate('businesses.deactivateButton')}</span>
                  </Button>
                ) : (
                  <Button
                    type="button"
                    variant="outline"
                    size="sm"
                    disabled={activate.isPending}
                    onClick={() => void handleActivate()}
                  >
                    <CheckCircle2 className="h-4 w-4" aria-hidden="true" />
                    <span>{translate('businesses.activateButton')}</span>
                  </Button>
                )}
                <Button
                  type="button"
                  variant="outline"
                  size="sm"
                  onClick={() => setDeleteBusinessConfirmOpen(true)}
                >
                  <Trash2 className="h-4 w-4" aria-hidden="true" />
                  <span>{translate('businesses.deleteButton')}</span>
                </Button>
              </>
            ) : null}
            <Button asChild variant="ghost" size="sm">
              <Link to="/businesses">
                <ArrowLeft className="h-4 w-4" aria-hidden="true" />
                <span>{translate('businesses.backToList')}</span>
              </Link>
            </Button>
          </div>
        }
      />

      {!business.active ? (
        <div
          role="status"
          className="flex items-start gap-2.5 rounded-md border border-warning-border bg-warning-bg px-4 py-3 text-sm text-warning-fg"
        >
          <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
          <span>{translate('businesses.inactiveBanner')}</span>
        </div>
      ) : null}

      {actionError ? <ProblemAlert error={actionError} /> : null}

      <div role="tablist" aria-label={business.name} className="flex gap-2 border-b border-border">
        <button
          ref={overviewTabRef}
          id={overviewTabId}
          type="button"
          role="tab"
          aria-selected={activeTab === 'overview'}
          aria-controls={overviewPanelId}
          tabIndex={activeTab === 'overview' ? 0 : -1}
          onClick={() => setActiveTab('overview')}
          onKeyDown={handleTabKeyDown}
          className={cn(
            'border-b-2 px-3 py-2 text-sm font-medium transition-colors cursor-pointer focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring',
            activeTab === 'overview'
              ? 'border-primary text-foreground'
              : 'border-transparent text-muted-foreground hover:text-foreground',
          )}
        >
          {translate('businesses.tabs.overview')}
        </button>

        {contactAccess.canRead ? (
          <button
            ref={contactsTabRef}
            id={contactsTabId}
            type="button"
            role="tab"
            aria-selected={activeTab === 'contacts'}
            aria-controls={contactsPanelId}
            tabIndex={activeTab === 'contacts' ? 0 : -1}
            onClick={() => setActiveTab('contacts')}
            onKeyDown={handleTabKeyDown}
            className={cn(
              'border-b-2 px-3 py-2 text-sm font-medium transition-colors cursor-pointer focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring',
              activeTab === 'contacts'
                ? 'border-primary text-foreground'
                : 'border-transparent text-muted-foreground hover:text-foreground',
            )}
          >
            {translate('businesses.tabs.contacts', { count: contactCount })}
          </button>
        ) : null}
      </div>

      {activeTab === 'overview' ? (
        <Card id={overviewPanelId} role="tabpanel" aria-labelledby={overviewTabId}>
          <CardHeader>
            <CardTitle>{translate('businesses.overview.detailsHeading')}</CardTitle>
          </CardHeader>
          <CardContent>
            <dl className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
              <div>
                <dt className="text-xs font-medium text-muted-foreground">
                  {translate('businesses.overview.website')}
                </dt>
                <dd className="mt-1 text-sm">
                  <SafeExternalUrlValue rawUrl={business.website} emptyText={emptyValue} />
                </dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-muted-foreground">
                  {translate('businesses.overview.email')}
                </dt>
                <dd className="mt-1 text-sm">{business.email || emptyValue}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-muted-foreground">
                  {translate('businesses.overview.phonePrimary')}
                </dt>
                <dd className="mt-1 text-sm">{business.phonePrimary || emptyValue}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-muted-foreground">
                  {translate('businesses.overview.phoneSecondary')}
                </dt>
                <dd className="mt-1 text-sm">{business.phoneSecondary || emptyValue}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-muted-foreground">
                  {translate('businesses.overview.address')}
                </dt>
                <dd className="mt-1 text-sm">{formattedAddress || emptyValue}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-muted-foreground">
                  {translate('businesses.overview.contactsCount')}
                </dt>
                <dd className="mt-1 text-sm tabular-nums">{contactCount}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-muted-foreground">
                  {translate('businesses.overview.services')}
                </dt>
                <dd className="mt-1 text-sm">{business.services || emptyValue}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-muted-foreground">
                  {translate('businesses.overview.code')}
                </dt>
                <dd className="mt-1 text-sm">{business.code || emptyValue}</dd>
              </div>
              <div>
                <dt className="text-xs font-medium text-muted-foreground">
                  {translate('businesses.overview.externalRef')}
                </dt>
                <dd className="mt-1 text-sm">{business.externalRef || emptyValue}</dd>
              </div>
            </dl>
          </CardContent>
        </Card>
      ) : null}

      {activeTab === 'contacts' && contactAccess.canRead ? (
        <div
          id={contactsPanelId}
          role="tabpanel"
          aria-labelledby={contactsTabId}
          className="space-y-4"
        >
          {showContactsCapNotice ? (
            <div
              role="status"
              className="rounded-md border border-border bg-surface-subtle px-4 py-2.5 text-sm text-foreground"
            >
              {translate('businesses.contactsCapNotice', {
                shown: loadedContacts.length,
                total: summaryQuery.data?.contactCount ?? loadedContacts.length,
              })}
            </div>
          ) : null}
          <DataTable
            columns={contactColumns}
            data={loadedContacts}
            getRowId={(row) => row.id}
            isLoading={businessContactsQuery.isLoading}
            error={businessContactsQuery.error}
            onRetry={() => void businessContactsQuery.refetch()}
            searchPlaceholder={translate('contacts.searchPlaceholder')}
            emptyIcon={Users}
            emptyTitle={translate('contacts.businessContactsEmptyTitle')}
            emptyDescription={translate('contacts.businessContactsEmptyDescription')}
            ariaLabel={translate('contacts.title')}
            toolbarContent={
              contactAccess.canWrite ? (
                <Button
                  type="button"
                  size="sm"
                  disabled={!business.active}
                  onClick={() => setAddContactOpen(true)}
                >
                  <Plus className="h-4 w-4" aria-hidden="true" />
                  <span>{translate('contacts.addButton')}</span>
                </Button>
              ) : null
            }
          />
        </div>
      ) : null}

      <BusinessFormDialog
        open={editBusinessOpen}
        onOpenChange={setEditBusinessOpen}
        existingBusiness={business}
      />

      <ContactFormDialog
        open={addContactOpen}
        onOpenChange={setAddContactOpen}
        lockedBusinessId={business.id}
        lockedBusinessName={business.name}
      />

      <ContactFormDialog
        open={Boolean(editingContact)}
        onOpenChange={(nextOpen) => {
          if (!nextOpen) {
            setEditingContactId(null);
          }
        }}
        existingContact={editingContact}
      />

      <ConfirmDialog
        open={deactivateConfirmOpen}
        onOpenChange={setDeactivateConfirmOpen}
        title={translate('businesses.deactivateConfirmTitle', { name: business.name })}
        description={translate('businesses.deactivateConfirmDescription')}
        confirmLabel={translate('businesses.deactivateConfirmButton')}
        isPending={deactivate.isPending}
        onConfirm={handleConfirmDeactivate}
      />

      <ConfirmDialog
        open={deleteBusinessConfirmOpen}
        onOpenChange={setDeleteBusinessConfirmOpen}
        title={translate('businesses.deleteConfirmTitle', { name: business.name })}
        description={translate('businesses.deleteConfirmDescription')}
        confirmLabel={translate('businesses.deleteConfirmButton')}
        variant="destructive"
        isPending={removeBusiness.isPending}
        onConfirm={handleConfirmDeleteBusiness}
      />

      <ConfirmDialog
        open={Boolean(contactToDelete)}
        onOpenChange={(nextOpen) => {
          if (!nextOpen) {
            setContactToDelete(null);
          }
        }}
        title={translate('contacts.deleteConfirmTitle', {
          name: contactToDelete?.fullName ?? '',
        })}
        description={translate('contacts.deleteConfirmDescription')}
        confirmLabel={translate('contacts.deleteConfirmButton')}
        variant="destructive"
        isPending={removeContact.isPending}
        onConfirm={handleConfirmDeleteContact}
      />
    </div>
  );
}
