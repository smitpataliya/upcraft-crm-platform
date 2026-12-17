package com.upcraft.crm.master.dto.request;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/masters/{typeCode}/reorder}.
 *
 * @param orderedItemIds every item of the list (active and inactive), in the new display order
 */
public record ReorderMasterItemsRequestDTO(
        @NotEmpty(message = "The list of items is required")
        @Size(max = 1000, message = "Too many items")
        List<@NotNull(message = "An item id is empty") UUID> orderedItemIds) {
}
