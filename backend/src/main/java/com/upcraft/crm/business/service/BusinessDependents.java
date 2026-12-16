package com.upcraft.crm.business.service;

import java.util.UUID;

import org.springframework.modulith.NamedInterface;

/**
 * What depends on a business, answered by the modules that own those records. It lets the business module refuse a
 * delete and show counts without depending on the contact module (which already depends on this one). Implemented by
 * the contact module now; leads and deals add their own later.
 */
@NamedInterface("api")
public interface BusinessDependents {

    /**
     * Counts the contacts of a business, active or not, not deleted.
     *
     * @param businessId the business
     * @return how many contacts it has
     */
    long countContacts(UUID businessId);
}
