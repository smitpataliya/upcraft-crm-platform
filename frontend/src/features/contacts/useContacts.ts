import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useAuth } from '@/features/auth/useAuth';
import {
  createContact,
  deleteContact,
  fetchContacts,
  fetchContactsOfBusiness,
  updateContact,
  type ContactResponseDTO,
  type CreateContactRequestDTO,
  type PageResponseDTOContactResponseDTO,
  type UpdateContactRequestDTO,
} from '@/features/contacts/contacts-api';
import { ApiProblemError } from '@/lib/problem';
import { queryKeys, type ContactsQueryFilters } from '@/lib/query-keys';

const CONTACTS_STALE_TIME_MS = 15_000;

/**
 * Queries one page of CRM contacts scoped to the active tenant (GET /api/v1/contacts).
 */
export function useContactsQuery(filters: ContactsQueryFilters, enabled = true) {
  const { status, tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const isReady = status === 'authenticated' && tenant !== null && enabled;

  return useQuery<PageResponseDTOContactResponseDTO>({
    queryKey: queryKeys.contactsList(tenantId, filters),
    queryFn: () =>
      fetchContacts({
        q: filters.searchText?.trim() || undefined,
        businessId: filters.businessId || undefined,
        active: filters.active,
        emailUnsubscribed: filters.unsubscribedOnly ? true : undefined,
        page: filters.page,
        size: filters.size,
        sortBy: filters.sortBy,
        sortDirection: filters.sortDirection,
      }),
    enabled: isReady,
    staleTime: CONTACTS_STALE_TIME_MS,
  });
}

/**
 * Queries all contacts of one CRM business scoped to the active tenant (GET /api/v1/businesses/{businessId}/contacts).
 */
export function useBusinessContactsQuery(businessId: string, enabled = true) {
  const { status, tenant } = useAuth();
  const tenantId = tenant?.id ?? '';
  const isReady = status === 'authenticated' && tenant !== null && Boolean(businessId) && enabled;

  return useQuery<ContactResponseDTO[]>({
    queryKey: queryKeys.businessContacts(tenantId, businessId),
    queryFn: () => fetchContactsOfBusiness(businessId),
    enabled: isReady,
    staleTime: CONTACTS_STALE_TIME_MS,
  });
}

/**
 * Mutations for creating, updating, and deleting CRM contacts.
 * Refetches contact and parent business summary caches on success and on 409 CONTACT_VERSION_CONFLICT.
 */
export function useContactMutations() {
  const queryClient = useQueryClient();
  const { tenant } = useAuth();
  const tenantId = tenant?.id ?? '';

  async function invalidateContacts(businessId?: string): Promise<void> {
    if (!tenantId) {
      return;
    }
    const invalidations: Promise<void>[] = [
      queryClient.invalidateQueries({ queryKey: queryKeys.contactsScope(tenantId) }),
    ];
    if (businessId) {
      invalidations.push(
        queryClient.invalidateQueries({
          queryKey: queryKeys.businessContacts(tenantId, businessId),
        }),
        queryClient.invalidateQueries({
          queryKey: queryKeys.businessSummary(tenantId, businessId),
        }),
      );
    } else {
      invalidations.push(
        queryClient.invalidateQueries({ queryKey: queryKeys.businessesScope(tenantId) }),
      );
    }
    await Promise.all(invalidations);
  }

  const create = useMutation({
    mutationFn: (payload: CreateContactRequestDTO) => createContact(payload),
    onSuccess: (createdContact) => invalidateContacts(createdContact.businessId),
  });

  const update = useMutation({
    mutationFn: (input: {
      contactId: string;
      businessId: string;
      payload: UpdateContactRequestDTO;
    }) => updateContact(input.contactId, input.payload),
    onSuccess: (updatedContact) => invalidateContacts(updatedContact.businessId),
    onError: async (error, variables) => {
      if (error instanceof ApiProblemError && error.code === 'CONTACT_VERSION_CONFLICT') {
        await invalidateContacts(variables.businessId);
      }
    },
  });

  const remove = useMutation({
    mutationFn: (input: { contactId: string; businessId: string }) =>
      deleteContact(input.contactId),
    onSuccess: (_data, variables) => invalidateContacts(variables.businessId),
  });

  return { create, update, remove };
}
