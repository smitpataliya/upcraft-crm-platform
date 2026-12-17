package com.upcraft.crm.master.service;

import java.util.UUID;

/**
 * Gives a workspace the system items of every list (ADR-0016). It adds only what is missing and never overwrites an
 * item a business has edited, so running it again changes nothing.
 */
public interface MasterSeedService {

    /**
     * Adds the system items the workspace lacks. Must be called inside a write transaction bound to the workspace
     * (the provisioning transaction, or the backfill's own); it never starts one, so a failure rolls back the
     * caller's work too.
     *
     * @param tenantId the workspace, the same one the transaction is bound to
     * @return how many items were added
     * @throws IllegalStateException when there is no active transaction
     */
    int seedMissingItems(UUID tenantId);
}
