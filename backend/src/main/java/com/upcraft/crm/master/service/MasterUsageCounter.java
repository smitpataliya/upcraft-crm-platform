package com.upcraft.crm.master.service;

import java.util.UUID;

import org.springframework.modulith.NamedInterface;

/**
 * Implemented by a module that stores references to the items of one list (inquiries refer to their status, follow-ups
 * to their mode). The master module asks every counter of the list before it lets an item be deleted, so it never has
 * to know the modules that use its lists. Called inside a write transaction of the current workspace.
 */
@NamedInterface("api")
public interface MasterUsageCounter {

    /**
     * Names the list this counter answers for.
     *
     * @return the list code, for example INQUIRY_STATUS
     */
    String typeCode();

    /**
     * Counts the live records that refer to the item, in the current workspace.
     *
     * @param masterItemId the item
     * @return how many records use it
     */
    long countUsage(UUID masterItemId);
}
