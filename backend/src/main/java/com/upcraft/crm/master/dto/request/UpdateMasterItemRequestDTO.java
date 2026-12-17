package com.upcraft.crm.master.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.upcraft.crm.common.validation.PlainText;

/**
 * Body of {@code PATCH /api/v1/masters/{typeCode}/items/{itemId}}. Every field is sent as it should be stored; a
 * system item's code and category must come back unchanged.
 *
 * @param code the item code
 * @param label the name people see (required)
 * @param category the workflow category, or null for lists without categories
 * @param color a colour such as #2563EB, or null
 * @param sortOrder the display order
 * @param version the version the editor loaded; an older one is refused
 */
public record UpdateMasterItemRequestDTO(
        @NotBlank(message = "Code is required")
        @Size(max = 60, message = "Code must be at most 60 characters")
        @Pattern(regexp = "^[A-Z][A-Z0-9_]*$", message = "Code may contain capital letters, digits and underscores, "
                + "and must start with a letter")
        String code,

        @NotBlank(message = "Label is required")
        @Size(max = 120, message = "Label must be at most 120 characters")
        @PlainText
        String label,

        @Size(max = 40, message = "Category must be at most 40 characters")
        @PlainText
        String category,

        @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "Color must look like #2563EB")
        String color,

        @NotNull(message = "Order is required")
        @Min(value = 0, message = "Order must be 0 or more")
        @Max(value = 100000, message = "Order must be at most 100000")
        Integer sortOrder,

        @NotNull(message = "Version is required")
        Long version) {
}
