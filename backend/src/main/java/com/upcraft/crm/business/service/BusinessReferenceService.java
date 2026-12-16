package com.upcraft.crm.business.service;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

import org.springframework.modulith.NamedInterface;

/**
 * What other modules (contacts now; leads, deals and tickets later) may ask about a business without knowing how it
 * is stored. Every method must run inside a transaction of the current workspace, so a business of another
 * workspace is never found.
 */
@NamedInterface("api")
public interface BusinessReferenceService {

    /**
     * Finds a business of the current workspace that is active, and keeps it from being deleted until the caller's
     * transaction ends.
     *
     * @param businessId the business
     * @return its id and name
     * @throws com.upcraft.crm.common.exception.NotFoundException when there is no such business here
     * @throws com.upcraft.crm.common.exception.ConflictException when the business is inactive
     */
    BusinessReference requireActiveBusiness(UUID businessId);

    /**
     * Looks up the names of businesses, for showing next to their contacts.
     *
     * @param businessIds the businesses
     * @return business id to name; ids that do not exist in this workspace are missing from the map
     */
    Map<UUID, String> findNames(Collection<UUID> businessIds);

    /**
     * Whether a business exists in the current workspace (active or not).
     *
     * @param businessId the business
     * @return true when it exists and is not deleted
     */
    boolean exists(UUID businessId);

    /**
     * A business as other modules see it.
     *
     * @param id the business id
     * @param name the business name
     */
    @NamedInterface("api")
    record BusinessReference(UUID id, String name) {
    }
}
