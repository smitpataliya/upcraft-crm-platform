package com.upcraft.crm.engagement.dto.response;

import java.util.UUID;

import org.springframework.modulith.NamedInterface;

/**
 * A contact as shown next to a follow-up or conversation: the name only.
 *
 * @param id the contact id
 * @param fullName the contact's name
 */
@NamedInterface("api")
public record ContactSummaryDTO(UUID id, String fullName) {
}
