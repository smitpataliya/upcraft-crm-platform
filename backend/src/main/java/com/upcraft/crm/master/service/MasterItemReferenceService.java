package com.upcraft.crm.master.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.modulith.NamedInterface;

/**
 * What other modules (engagement now; inquiry, lead and deal later) may ask about list items without knowing how they
 * are stored. Every method must run inside a transaction of the current workspace, so an item of another workspace is
 * never found.
 */
@NamedInterface("api")
public interface MasterItemReferenceService {

    /**
     * Finds an item that may be chosen for a new entry: it exists in the current workspace, belongs to the given list
     * and is active.
     *
     * @param typeCode the list the item must belong to
     * @param itemId the item
     * @return the item, or empty when it does not exist here, belongs to another list, or is inactive
     */
    Optional<MasterItemReference> findActiveItem(String typeCode, UUID itemId);

    /**
     * Looks up items to show next to the records that use them. Inactive items are included, because old records keep
     * showing the item they were saved with.
     *
     * @param itemIds the items
     * @return item id to item; ids that do not exist in this workspace are missing from the map
     */
    Map<UUID, MasterItemReference> findItems(Collection<UUID> itemIds);

    /**
     * Finds an item of a list by its code, active or not. Used for system items (their codes are locked), which the
     * code itself must be able to set, for example a new inquiry's first status.
     *
     * @param typeCode the list the item must belong to
     * @param itemCode the item's code
     * @return the item, or empty when the list has no item with this code in the current workspace
     */
    Optional<MasterItemReference> findItemByCode(String typeCode, String itemCode);

    /**
     * Lists the ids of the items of one group of a list, active or not, so a screen can filter by group.
     *
     * @param typeCode the list
     * @param category the group, for example OPEN
     * @return the item ids; empty when the group has no items
     */
    List<UUID> findItemIdsByCategory(String typeCode, String category);
}
