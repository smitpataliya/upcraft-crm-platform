package com.upcraft.crm.probe.web;

/**
 * Response body of the probe endpoint, used to check that springdoc describes it in the OpenAPI document.
 *
 * @param message text built by the beta module
 */
public record ProbeResponseDTO(String message) {
}
