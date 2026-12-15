package com.upcraft.crm.common.dto;

/**
 * One invalid field in a validation failure, returned in the {@code errors} member of the problem
 * response so a form can mark the right input.
 *
 * @param field name of the request field
 * @param message short reason, safe to show to the user
 */
public record FieldErrorResponseDTO(String field, String message) {
}
