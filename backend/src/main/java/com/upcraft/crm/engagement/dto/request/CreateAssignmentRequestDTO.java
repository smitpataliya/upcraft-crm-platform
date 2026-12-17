package com.upcraft.crm.engagement.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

import org.springframework.modulith.NamedInterface;

/**
 * Body of a request that makes a person responsible for a parent record.
 *
 * @param assigneeUserId the account of the person; it must be an active member of the business (required)
 */
@NamedInterface("api")
public record CreateAssignmentRequestDTO(
        @NotNull(message = "Person is required")
        UUID assigneeUserId) {
}
