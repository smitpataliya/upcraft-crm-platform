package com.upcraft.crm.master.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.upcraft.crm.iam.access.AnyAuthenticated;
import com.upcraft.crm.iam.security.AuthenticatedUser;
import com.upcraft.crm.iam.security.CurrentUserResolver;
import com.upcraft.crm.master.dto.request.CreateMasterItemRequestDTO;
import com.upcraft.crm.master.dto.request.ReorderMasterItemsRequestDTO;
import com.upcraft.crm.master.dto.request.UpdateMasterItemRequestDTO;
import com.upcraft.crm.master.dto.response.MasterItemResponseDTO;
import com.upcraft.crm.master.dto.response.MasterTypeResponseDTO;
import com.upcraft.crm.master.service.MasterAccessChecker;
import com.upcraft.crm.master.service.MasterItemService;

/**
 * HTTP entry point for the simple lists of the signed-in workspace. Reading is open to every signed-in member (the
 * labels fill dropdowns on every screen). Changing needs Write on the page that guards the list, which depends on the
 * list, so each change endpoint asks {@link MasterAccessChecker} first; an unmarked change endpoint is impossible
 * because the whole class carries {@code @AnyAuthenticated} and every change method calls the checker.
 */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@AnyAuthenticated
@Tag(name = "Master lists")
public class MasterController {

    private final MasterItemService masterItemService;
    private final MasterAccessChecker masterAccessChecker;
    private final CurrentUserResolver currentUserResolver;

    /**
     * Lists the list definitions.
     *
     * @return 200 with the definitions in screen order
     */
    @GetMapping("/master-types")
    @Operation(summary = "List the master list definitions")
    public ResponseEntity<List<MasterTypeResponseDTO>> listTypes() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(masterItemService.listTypes());
    }

    /**
     * Lists the items of one list.
     *
     * @param typeCode the list, for example INQUIRY_STATUS
     * @param active true for the active items only, false for the inactive only, left out for all
     * @return 200 with the items in display order; 404 for an unknown list
     */
    @GetMapping("/masters/{typeCode}/items")
    @Operation(summary = "List the items of one master list")
    public ResponseEntity<List<MasterItemResponseDTO>> listItems(@PathVariable String typeCode,
            @RequestParam(required = false) Boolean active) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(masterItemService.listItems(typeCode, active));
    }

    /**
     * Adds an item to a list.
     *
     * @param typeCode the list
     * @param createMasterItemRequestDTO the fields
     * @return 201 with the item; 400 for invalid input; 403 without Write on the list's page; 409 for a taken code
     */
    @PostMapping("/masters/{typeCode}/items")
    @Operation(summary = "Add an item to a master list")
    public ResponseEntity<MasterItemResponseDTO> createItem(@PathVariable String typeCode,
            @Valid @RequestBody CreateMasterItemRequestDTO createMasterItemRequestDTO) {
        masterAccessChecker.requireWrite(typeCode);
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        MasterItemResponseDTO createdItem = masterItemService.createItem(typeCode, createMasterItemRequestDTO,
                actor.userId(), actor.tenantId());
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(createdItem);
    }

    /**
     * Changes an item.
     *
     * @param typeCode the list
     * @param itemId the item
     * @param updateMasterItemRequestDTO the fields and the version the editor loaded
     * @return 200 with the item; 403 without Write; 404 when it does not exist here; 409 for an outdated version, a
     *         taken code or a locked system item
     */
    @PatchMapping("/masters/{typeCode}/items/{itemId}")
    @Operation(summary = "Change an item of a master list")
    public ResponseEntity<MasterItemResponseDTO> updateItem(@PathVariable String typeCode, @PathVariable UUID itemId,
            @Valid @RequestBody UpdateMasterItemRequestDTO updateMasterItemRequestDTO) {
        masterAccessChecker.requireWrite(typeCode);
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(masterItemService.updateItem(typeCode,
                itemId, updateMasterItemRequestDTO, actor.userId(), actor.tenantId()));
    }

    /**
     * Deactivates an item: hidden from new entries, still shown on old records.
     *
     * @param typeCode the list
     * @param itemId the item
     * @return 200 with the item; 403 without Write; 404 when it does not exist here; 409 for the last active item
     *         of its category
     */
    @PostMapping("/masters/{typeCode}/items/{itemId}/deactivate")
    @Operation(summary = "Deactivate an item of a master list")
    public ResponseEntity<MasterItemResponseDTO> deactivateItem(@PathVariable String typeCode,
            @PathVariable UUID itemId) {
        masterAccessChecker.requireWrite(typeCode);
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(masterItemService.setActive(typeCode, itemId, false, actor.userId(), actor.tenantId()));
    }

    /**
     * Reactivates an item.
     *
     * @param typeCode the list
     * @param itemId the item
     * @return 200 with the item; 403 without Write; 404 when it does not exist here
     */
    @PostMapping("/masters/{typeCode}/items/{itemId}/reactivate")
    @Operation(summary = "Reactivate an item of a master list")
    public ResponseEntity<MasterItemResponseDTO> reactivateItem(@PathVariable String typeCode,
            @PathVariable UUID itemId) {
        masterAccessChecker.requireWrite(typeCode);
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(masterItemService.setActive(typeCode, itemId, true, actor.userId(), actor.tenantId()));
    }

    /**
     * Puts the items of a list in a new display order.
     *
     * @param typeCode the list
     * @param reorderMasterItemsRequestDTO every item of the list, in the new order
     * @return 200 with the items in the new order; 400 when the ids are not exactly the items; 403 without Write
     */
    @PostMapping("/masters/{typeCode}/reorder")
    @Operation(summary = "Reorder the items of a master list")
    public ResponseEntity<List<MasterItemResponseDTO>> reorderItems(@PathVariable String typeCode,
            @Valid @RequestBody ReorderMasterItemsRequestDTO reorderMasterItemsRequestDTO) {
        masterAccessChecker.requireWrite(typeCode);
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(masterItemService.reorder(typeCode,
                reorderMasterItemsRequestDTO, actor.userId(), actor.tenantId()));
    }

    /**
     * Deletes an item that is not a system item and that nothing refers to.
     *
     * @param typeCode the list
     * @param itemId the item
     * @return 204; 403 without Write; 404 when it does not exist here; 409 for a system item or an item in use
     */
    @DeleteMapping("/masters/{typeCode}/items/{itemId}")
    @Operation(summary = "Delete an item of a master list")
    public ResponseEntity<Void> deleteItem(@PathVariable String typeCode, @PathVariable UUID itemId) {
        masterAccessChecker.requireWrite(typeCode);
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        masterItemService.deleteItem(typeCode, itemId, actor.userId(), actor.tenantId());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
