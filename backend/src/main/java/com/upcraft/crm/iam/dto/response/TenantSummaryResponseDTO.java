package com.upcraft.crm.iam.dto.response;

import java.util.UUID;

/**
 * A business the user can work in.
 *
 * @param id the business id
 * @param name the business display name
 */
public record TenantSummaryResponseDTO(UUID id, String name) {
}
