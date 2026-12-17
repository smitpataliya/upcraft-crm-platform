package com.upcraft.crm.engagement.dto.response;

import java.util.UUID;

import org.springframework.modulith.NamedInterface;

/**
 * A list item as shown next to a follow-up or conversation. An inactive item is still shown on the old records that
 * use it.
 *
 * @param id the item id
 * @param code the item code
 * @param label the text to show
 * @param active false when the item can no longer be chosen for new entries
 */
@NamedInterface("api")
public record MasterItemSummaryDTO(UUID id, String code, String label, boolean active) {
}
