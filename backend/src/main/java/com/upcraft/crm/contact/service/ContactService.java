package com.upcraft.crm.contact.service;

import java.util.List;
import java.util.UUID;

import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.contact.dto.request.CreateContactRequestDTO;
import com.upcraft.crm.contact.dto.request.UpdateContactRequestDTO;
import com.upcraft.crm.contact.dto.response.ContactResponseDTO;

/**
 * The contacts of the current workspace: list, read, create, edit, delete. Every write is checked against the
 * version the editor loaded, writes its audit entry in the same transaction, and keeps personal data out of the
 * audit entry.
 */
public interface ContactService {

    /**
     * Lists contacts, newest first unless a sort is given.
     *
     * @param searchText text matched against name, email and phone, or null
     * @param businessId only the contacts of this business, or null
     * @param active only active (true) or only inactive (false) contacts, or null for both
     * @param emailUnsubscribed only contacts that did (true) or did not (false) unsubscribe, or null for both
     * @param page the zero-based page number
     * @param size the page size, 1 to 100
     * @param sortBy fullName, title or createdAt, or null for createdAt
     * @param sortDirection ASC or DESC, or null for DESC
     * @return the page
     */
    PageResponseDTO<ContactResponseDTO> listContacts(String searchText, UUID businessId, Boolean active,
            Boolean emailUnsubscribed, int page, int size, String sortBy, String sortDirection);

    /**
     * Lists the contacts of one business, in name order, in one unpaged list (a business is limited to a few
     * hundred contacts on its page).
     *
     * @param businessId the business
     * @return up to 200 contacts
     */
    List<ContactResponseDTO> listContactsOfBusiness(UUID businessId);

    /**
     * Returns one contact.
     *
     * @param contactId the contact
     * @return the contact
     */
    ContactResponseDTO getContact(UUID contactId);

    /**
     * Creates a contact under an active business of this workspace.
     *
     * @param createContactRequestDTO the fields
     * @param actorUserId who creates it
     * @param tenantId the workspace
     * @return the new contact
     */
    ContactResponseDTO createContact(CreateContactRequestDTO createContactRequestDTO, UUID actorUserId,
            UUID tenantId);

    /**
     * Changes a contact.
     *
     * @param contactId the contact
     * @param updateContactRequestDTO the fields and the version the editor loaded
     * @param actorUserId who changes it
     * @param tenantId the workspace
     * @return the changed contact
     */
    ContactResponseDTO updateContact(UUID contactId, UpdateContactRequestDTO updateContactRequestDTO,
            UUID actorUserId, UUID tenantId);

    /**
     * Deletes a contact (soft delete).
     *
     * @param contactId the contact
     * @param actorUserId who deletes it
     * @param tenantId the workspace
     */
    void deleteContact(UUID contactId, UUID actorUserId, UUID tenantId);
}
