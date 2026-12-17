import { z } from 'zod';
import type { ContactTrait } from '@/features/contacts/contact-traits';
import { apiClient, unwrapJsonResponse, unwrapVoidResponse } from '@/lib/api/client';
import type { components, operations } from '@/lib/api/schema.generated';

/**
 * Generated DTO types for CRM contacts.
 */
export type ContactResponseDTO = components['schemas']['ContactResponseDTO'];
export type CreateContactRequestDTO = components['schemas']['CreateContactRequestDTO'];
export type UpdateContactRequestDTO = components['schemas']['UpdateContactRequestDTO'];
export type PageResponseDTOContactResponseDTO =
  components['schemas']['PageResponseDTOContactResponseDTO'];
export type ListContactsQuery = NonNullable<operations['listContacts']['parameters']['query']>;

// Accept any string at runtime so newly added server traits render as raw text instead of failing parse.
const contactTraitSchema = z.string().transform((value) => value as ContactTrait);

const contactResponseSchema = z.object({
  id: z.string().uuid(),
  businessId: z.string().uuid(),
  businessName: z.string(),
  fullName: z.string(),
  title: z.string(),
  email: z.string().nullable().optional(),
  phone: z.string().nullable().optional(),
  linkedinUrl: z.string().nullable().optional(),
  responsibility: z.string(),
  remarks: z.string().nullable().optional(),
  workingHoursStart: z.string().nullable().optional(),
  workingHoursEnd: z.string().nullable().optional(),
  active: z.boolean(),
  emailUnsubscribed: z.boolean(),
  traits: z.array(contactTraitSchema),
  createdAt: z.string(),
  updatedAt: z.string(),
  version: z.number(),
});

const contactPageSchema = z.object({
  content: z.array(contactResponseSchema),
  totalElements: z.number(),
  totalPages: z.number(),
  currentPage: z.number(),
  pageSize: z.number(),
});

const contactListSchema = z.array(contactResponseSchema);

/**
 * Fetches one page of CRM contacts from GET /api/v1/contacts.
 */
export async function fetchContacts(
  query: ListContactsQuery,
): Promise<PageResponseDTOContactResponseDTO> {
  const result = await apiClient.GET('/api/v1/contacts', {
    params: { query },
  });
  return contactPageSchema.parse(unwrapJsonResponse(result));
}

/**
 * Fetches up to 200 contacts belonging to one CRM business from GET /api/v1/businesses/{businessId}/contacts.
 */
export async function fetchContactsOfBusiness(businessId: string): Promise<ContactResponseDTO[]> {
  const result = await apiClient.GET('/api/v1/businesses/{businessId}/contacts', {
    params: { path: { businessId } },
  });
  return contactListSchema.parse(unwrapJsonResponse(result));
}

/**
 * Creates a CRM contact via POST /api/v1/contacts.
 */
export async function createContact(payload: CreateContactRequestDTO): Promise<ContactResponseDTO> {
  const result = await apiClient.POST('/api/v1/contacts', { body: payload });
  return contactResponseSchema.parse(unwrapJsonResponse(result));
}

/**
 * Updates a CRM contact via PATCH /api/v1/contacts/{contactId} with optimistic version check.
 */
export async function updateContact(
  contactId: string,
  payload: UpdateContactRequestDTO,
): Promise<ContactResponseDTO> {
  const result = await apiClient.PATCH('/api/v1/contacts/{contactId}', {
    params: { path: { contactId } },
    body: payload,
  });
  return contactResponseSchema.parse(unwrapJsonResponse(result));
}

/**
 * Soft-deletes a CRM contact via DELETE /api/v1/contacts/{contactId}.
 */
export async function deleteContact(contactId: string): Promise<void> {
  const result = await apiClient.DELETE('/api/v1/contacts/{contactId}', {
    params: { path: { contactId } },
  });
  unwrapVoidResponse(result);
}
