package com.upcraft.crm.contact.service;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

import org.springframework.modulith.NamedInterface;

/**
 * What other modules (engagement now; leads, deals and tickets later) may ask about contacts without knowing how they
 * are stored. Every method must run inside a transaction of the current workspace, so a contact of another workspace is
 * never found.
 */
@NamedInterface("api")
public interface ContactReferenceService {

    /**
     * Looks up contacts of the current workspace, for checking an id a caller sent and for showing names.
     *
     * @param contactIds the contacts
     * @return contact id to contact; ids that do not exist in this workspace (or are deleted) are missing from the map
     */
    Map<UUID, ContactReference> findContacts(Collection<UUID> contactIds);
}
