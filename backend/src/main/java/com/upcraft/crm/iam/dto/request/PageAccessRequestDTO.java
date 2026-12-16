package com.upcraft.crm.iam.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * One cell row of a matrix sent by the role editor.
 *
 * @param pageCode the page, as listed by {@code GET /api/v1/pages}
 * @param read whether the role may see the page and its data
 * @param write whether the role may create, edit and soft delete on the page; requires {@code read}
 */
public record PageAccessRequestDTO(
        @NotBlank(message = "Page code is required")
        @Size(max = 60, message = "Page code is too long")
        String pageCode,

        boolean read,

        boolean write) {
}
