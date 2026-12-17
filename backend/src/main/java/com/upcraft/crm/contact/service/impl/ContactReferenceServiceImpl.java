package com.upcraft.crm.contact.service.impl;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.upcraft.crm.contact.repository.ContactRepository;
import com.upcraft.crm.contact.service.ContactReference;
import com.upcraft.crm.contact.service.ContactReferenceService;

/**
 * Answers other modules' questions about contacts. Runs inside the caller's transaction, which is bound to the
 * workspace, so the tenant filter and Row-Level Security apply.
 */
@Service
public class ContactReferenceServiceImpl implements ContactReferenceService {

    private final ContactRepository contactRepository;

    /**
     * Creates the service.
     *
     * @param contactRepository reads contacts
     */
    public ContactReferenceServiceImpl(ContactRepository contactRepository) {
        this.contactRepository = contactRepository;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Map<UUID, ContactReference> findContacts(Collection<UUID> contactIds) {
        Map<UUID, ContactReference> referencesById = new HashMap<>();
        if (contactIds.isEmpty()) {
            return referencesById;
        }
        contactRepository.findAllById(contactIds).forEach(contactEntity -> referencesById.put(
                contactEntity.getId(), new ContactReference(contactEntity.getId(), contactEntity.getFullName())));
        return referencesById;
    }
}
