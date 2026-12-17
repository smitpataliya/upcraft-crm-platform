package com.upcraft.crm.master.service;

import java.util.List;
import java.util.UUID;

import com.upcraft.crm.master.dto.request.CreateMasterItemRequestDTO;
import com.upcraft.crm.master.dto.request.ReorderMasterItemsRequestDTO;
import com.upcraft.crm.master.dto.request.UpdateMasterItemRequestDTO;
import com.upcraft.crm.master.dto.response.MasterItemResponseDTO;
import com.upcraft.crm.master.dto.response.MasterTypeResponseDTO;

/**
 * Reading and maintaining the list items of the signed-in workspace. Who may maintain a list is decided before these
 * methods are called; they only apply the rules of the data.
 */
public interface MasterItemService {

    /**
     * Lists the list definitions.
     *
     * @return the definitions in screen order
     */
    List<MasterTypeResponseDTO> listTypes();

    /**
     * Lists the items of one list in display order.
     *
     * @param typeCode the list
     * @param active true for the active items only, false for the inactive only, null for all
     * @return the items
     * @throws com.upcraft.crm.common.exception.NotFoundException when the list does not exist
     */
    List<MasterItemResponseDTO> listItems(String typeCode, Boolean active);

    /**
     * Adds an item to a list.
     *
     * @param typeCode the list
     * @param createMasterItemRequestDTO the fields
     * @param actorUserId the member who adds it
     * @param tenantId the workspace
     * @return the new item
     * @throws com.upcraft.crm.common.exception.ConflictException when the code is taken or the list is full
     */
    MasterItemResponseDTO createItem(String typeCode, CreateMasterItemRequestDTO createMasterItemRequestDTO,
            UUID actorUserId, UUID tenantId);

    /**
     * Changes an item.
     *
     * @param typeCode the list
     * @param itemId the item
     * @param updateMasterItemRequestDTO the fields and the version the editor loaded
     * @param actorUserId the member who changes it
     * @param tenantId the workspace
     * @return the changed item
     * @throws com.upcraft.crm.common.exception.ConflictException for an outdated version, a taken code or a locked
     *         system item
     */
    MasterItemResponseDTO updateItem(String typeCode, UUID itemId, UpdateMasterItemRequestDTO updateMasterItemRequestDTO,
            UUID actorUserId, UUID tenantId);

    /**
     * Deactivates or reactivates an item. A deactivated item is hidden from new entries and still shown on old
     * records.
     *
     * @param typeCode the list
     * @param itemId the item
     * @param active the wanted state
     * @param actorUserId the member who changes it
     * @param tenantId the workspace
     * @return the item
     * @throws com.upcraft.crm.common.exception.ConflictException when it is the last active item of its category
     */
    MasterItemResponseDTO setActive(String typeCode, UUID itemId, boolean active, UUID actorUserId, UUID tenantId);

    /**
     * Puts the items of a list in a new display order.
     *
     * @param typeCode the list
     * @param reorderMasterItemsRequestDTO every item of the list, in the new order
     * @param actorUserId the member who reorders
     * @param tenantId the workspace
     * @return the items in the new order
     * @throws com.upcraft.crm.common.exception.BadRequestException when the ids are not exactly the items of the list
     */
    List<MasterItemResponseDTO> reorder(String typeCode, ReorderMasterItemsRequestDTO reorderMasterItemsRequestDTO,
            UUID actorUserId, UUID tenantId);

    /**
     * Deletes an item that is not a system item and that nothing refers to.
     *
     * @param typeCode the list
     * @param itemId the item
     * @param actorUserId the member who deletes it
     * @param tenantId the workspace
     * @throws com.upcraft.crm.common.exception.ConflictException when the item is a system item, is in use, or is
     *         the last active item of its category
     */
    void deleteItem(String typeCode, UUID itemId, UUID actorUserId, UUID tenantId);
}
