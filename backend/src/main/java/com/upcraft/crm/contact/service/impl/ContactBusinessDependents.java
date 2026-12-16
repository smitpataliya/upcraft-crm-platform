package com.upcraft.crm.contact.service.impl;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.upcraft.crm.business.service.BusinessDependents;
import com.upcraft.crm.contact.repository.ContactRepository;

/**
 * Tells the business module how many contacts a business has. Runs inside the caller's transaction, which is bound
 * to the workspace.
 */
@Component
public class ContactBusinessDependents implements BusinessDependents {

    private final ContactRepository contactRepository;

    /**
     * Creates the component.
     *
     * @param contactRepository counts contacts
     */
    public ContactBusinessDependents(ContactRepository contactRepository) {
        this.contactRepository = contactRepository;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public long countContacts(UUID businessId) {
        return contactRepository.countByBusinessId(businessId);
    }
}
