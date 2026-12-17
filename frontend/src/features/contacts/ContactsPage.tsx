import { Link } from '@tanstack/react-router';
import type { PaginationState, SortingState } from '@tanstack/react-table';
import { Contact, ExternalLink, Pencil, Plus, Trash2 } from 'lucide-react';
import { useCallback, useState } from 'react';
import { useTranslation } from 'react-i18next';
import { ConfirmDialog } from '@/components/kit/ConfirmDialog';
import { createDataTableColumnHelper } from '@/components/kit/data-table-utils';
import { DataTable } from '@/components/kit/DataTable';
import { PageHeader } from '@/components/kit/PageHeader';
import { ProblemAlert } from '@/components/kit/ProblemAlert';
import { StatusBadge } from '@/components/kit/StatusBadge';
import { showToast } from '@/components/kit/toast-store';
import { Badge } from '@/components/ui/badge';
import { Button } from '@/components/ui/button';
import { useAccess } from '@/features/access/useAccess';
import { BusinessPicker } from '@/features/businesses/BusinessPicker';
import { ContactFormDialog } from '@/features/contacts/ContactFormDialog';
import type { ContactResponseDTO } from '@/features/contacts/contacts-api';
import { useContactMutations, useContactsQuery } from '@/features/contacts/useContacts';
import { formatDateTime } from '@/lib/format-date';
import { toSafeHttpUrl } from '@/lib/safe-url';
import { cn } from '@/lib/utils';

type ContactStatusFilter = 'ALL' | 'ACTIVE' | 'INACTIVE';

const DEFAULT_PAGE_SIZE = 20;
const SORT_FIELDS = new Set(['fullName', 'title', 'createdAt']);
const contactColumnHelper = createDataTableColumnHelper<ContactResponseDTO>();

/**
 * CRM Contacts list screen with server-side search, business/status/unsubscribed filters,
 * sorting, pagination, and write-gated create/edit/delete actions.
 */
export function ContactsPage() {
  const { t: translate } = useTranslation();
  const contactAccess = useAccess('CONTACTS');
  const businessAccess = useAccess('BUSINESSES');
  const { remove } = useContactMutations();

  const [searchText, setSearchText] = useState('');
  const [statusFilter, setStatusFilter] = useState<ContactStatusFilter>('ALL');
  const [businessFilterId, setBusinessFilterId] = useState('');
  const [unsubscribedOnly, setUnsubscribedOnly] = useState(false);
  const [sorting, setSorting] = useState<SortingState>([{ id: 'fullName', desc: false }]);
  const [pagination, setPagination] = useState<PaginationState>({
    pageIndex: 0,
    pageSize: DEFAULT_PAGE_SIZE,
  });

  const [createOpen, setCreateOpen] = useState(false);
  const [editingContactId, setEditingContactId] = useState<string | null>(null);
  const [contactToDelete, setContactToDelete] = useState<ContactResponseDTO | null>(null);
  const [actionError, setActionError] = useState<unknown>(null);

  const primarySort = sorting[0];
  const sortBy = primarySort && SORT_FIELDS.has(primarySort.id) ? primarySort.id : 'fullName';
  const sortDirection = primarySort?.desc ? 'desc' : 'asc';
  const activeParam = statusFilter === 'ALL' ? undefined : statusFilter === 'ACTIVE' ? true : false;

  const contactsQuery = useContactsQuery({
    searchText: searchText || undefined,
    businessId: businessFilterId || undefined,
    active: activeParam,
    unsubscribedOnly: unsubscribedOnly || undefined,
    page: pagination.pageIndex,
    size: pagination.pageSize,
    sortBy,
    sortDirection,
  });

  const handleSearchChange = useCallback((nextSearch: string) => {
    setSearchText(nextSearch);
    setPagination((previous) => ({ ...previous, pageIndex: 0 }));
  }, []);

  async function handleConfirmDelete(): Promise<void> {
    if (!contactToDelete) {
      return;
    }
    setActionError(null);
    try {
      await remove.mutateAsync({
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

  const columns = contactColumnHelper.columns([
    contactColumnHelper.accessor('fullName', {
      header: translate('contacts.columns.fullName'),
      cell: ({ row }) => {
        const contact = row.original;
        const safeLinkedin = toSafeHttpUrl(contact.linkedinUrl);
        return (
          <div className="space-y-0.5">
            <span className="font-medium text-foreground">{contact.fullName}</span>
            {contact.linkedinUrl ? (
              <div>
                {safeLinkedin ? (
                  <a
                    href={safeLinkedin}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="inline-flex items-center gap-1 text-xs text-primary hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring"
                  >
                    <span>LinkedIn</span>
                    <ExternalLink className="h-3 w-3" aria-hidden="true" />
                  </a>
                ) : (
                  <span className="text-xs text-muted-foreground">{contact.linkedinUrl}</span>
                )}
              </div>
            ) : null}
          </div>
        );
      },
    }),
    contactColumnHelper.accessor('title', {
      header: translate('contacts.columns.title'),
    }),
    contactColumnHelper.accessor('businessName', {
      enableSorting: false,
      header: translate('contacts.columns.businessName'),
      cell: ({ row }) =>
        businessAccess.canRead ? (
          <Link
            to="/businesses/$businessId"
            params={{ businessId: row.original.businessId }}
            className="text-primary hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring"
          >
            {row.original.businessName}
          </Link>
        ) : (
          <span>{row.original.businessName}</span>
        ),
    }),
    contactColumnHelper.accessor((row) => row.email ?? '', {
      id: 'email',
      enableSorting: false,
      header: translate('contacts.columns.email'),
      cell: ({ row }) => row.original.email || <span className="text-muted-foreground">—</span>,
    }),
    contactColumnHelper.accessor((row) => row.phone ?? '', {
      id: 'phone',
      enableSorting: false,
      header: translate('contacts.columns.phone'),
      cell: ({ row }) => row.original.phone || <span className="text-muted-foreground">—</span>,
    }),
    contactColumnHelper.accessor('active', {
      enableSorting: false,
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
    contactColumnHelper.accessor('createdAt', {
      header: translate('contacts.columns.createdAt'),
      cell: (info) => <span className="whitespace-nowrap">{formatDateTime(info.getValue())}</span>,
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

  const statusOptions: { value: ContactStatusFilter; label: string }[] = [
    { value: 'ALL', label: translate('contacts.filterAll') },
    { value: 'ACTIVE', label: translate('contacts.filterActive') },
    { value: 'INACTIVE', label: translate('contacts.filterInactive') },
  ];

  const pageData = contactsQuery.data;
  // The edit dialog reads the live row, not the row captured on click, so after a version
  // conflict refetch it holds the current `version` and the next save can succeed.
  const editingContact =
    pageData?.content.find((contactRow) => contactRow.id === editingContactId) ?? null;
  // A new contact needs a parent business, and choosing one needs BUSINESSES read.
  const canCreateContact = contactAccess.canWrite && businessAccess.canRead;

  return (
    <div className="space-y-6">
      <PageHeader
        title={translate('contacts.title')}
        subtitle={translate('contacts.subtitle')}
        actions={
          canCreateContact ? (
            <Button type="button" onClick={() => setCreateOpen(true)}>
              <Plus className="h-4 w-4" aria-hidden="true" />
              <span>{translate('contacts.addButton')}</span>
            </Button>
          ) : null
        }
      />

      {actionError ? <ProblemAlert error={actionError} /> : null}

      <DataTable
        columns={columns}
        data={pageData?.content ?? []}
        getRowId={(row) => row.id}
        isLoading={contactsQuery.isLoading}
        error={contactsQuery.error}
        onRetry={() => void contactsQuery.refetch()}
        searchPlaceholder={translate('contacts.searchPlaceholder')}
        searchValue={searchText}
        onSearchChange={handleSearchChange}
        manualSorting
        manualPagination
        pageCount={pageData?.totalPages ?? 1}
        totalCount={pageData?.totalElements ?? 0}
        sorting={sorting}
        onSortingChange={setSorting}
        pagination={pagination}
        onPaginationChange={setPagination}
        emptyIcon={Contact}
        emptyTitle={translate('contacts.emptyTitle')}
        emptyDescription={translate('contacts.emptyDescription')}
        ariaLabel={translate('contacts.title')}
        toolbarContent={
          <div className="flex flex-wrap items-center gap-2">
            <div
              role="group"
              aria-label={translate('contacts.statusFilterLabel')}
              className="flex flex-wrap gap-1.5"
            >
              {statusOptions.map((option) => {
                const isSelected = statusFilter === option.value;
                return (
                  <button
                    key={option.value}
                    type="button"
                    aria-pressed={isSelected}
                    onClick={() => {
                      setStatusFilter(option.value);
                      setPagination((previous) => ({ ...previous, pageIndex: 0 }));
                    }}
                    className={cn(
                      'rounded-full border px-3 py-1 text-xs font-medium transition-colors cursor-pointer focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring',
                      isSelected
                        ? 'border-primary bg-primary-subtle text-primary-subtle-foreground'
                        : 'border-border bg-surface text-muted-foreground hover:bg-surface-subtle hover:text-foreground',
                    )}
                  >
                    {option.label}
                  </button>
                );
              })}
            </div>

            <button
              type="button"
              aria-pressed={unsubscribedOnly}
              onClick={() => {
                setUnsubscribedOnly((previous) => !previous);
                setPagination((previous) => ({ ...previous, pageIndex: 0 }));
              }}
              className={cn(
                'rounded-full border px-3 py-1 text-xs font-medium transition-colors cursor-pointer focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ring',
                unsubscribedOnly
                  ? 'border-warning-border bg-warning-bg text-warning-fg'
                  : 'border-border bg-surface text-muted-foreground hover:bg-surface-subtle hover:text-foreground',
              )}
            >
              {translate('contacts.unsubscribedOnly')}
            </button>

            {businessAccess.canRead ? (
              <BusinessPicker
                value={businessFilterId}
                onChange={(nextBusinessId) => {
                  setBusinessFilterId(nextBusinessId);
                  setPagination((previous) => ({ ...previous, pageIndex: 0 }));
                }}
                activeOnly={false}
                emptyOptionLabel={translate('contacts.allBusinesses')}
                selectAriaLabel={translate('contacts.businessFilterLabel')}
                className="w-56"
              />
            ) : null}
          </div>
        }
      />

      <ContactFormDialog open={createOpen} onOpenChange={setCreateOpen} />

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
        isPending={remove.isPending}
        onConfirm={handleConfirmDelete}
      />
    </div>
  );
}
