package com.upcraft.crm.master.dto.response;

import java.time.Instant;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One list item as the screens show it.
 *
 * @param id the item id
 * @param typeCode the list the item belongs to
 * @param code the item code
 * @param label the name people see
 * @param category the workflow category, or null
 * @param color the colour, or null
 * @param sortOrder the display order
 * @param system true for an item every business gets; its code and category cannot change and it cannot be deleted
 * @param active false when the item is hidden from new entries but still shown on old records
 * @param createdAt when the item was created
 * @param updatedAt when the item was last changed
 * @param version the version to send back when editing
 */
public record MasterItemResponseDTO(UUID id, String typeCode, String code, String label,
        @Schema(nullable = true) String category, @Schema(nullable = true) String color, int sortOrder,
        boolean system, boolean active, Instant createdAt, Instant updatedAt, long version) {
}
