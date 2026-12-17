package com.upcraft.crm.master.service;

import java.util.UUID;

import org.springframework.modulith.NamedInterface;

/**
 * A list item as other modules see it.
 *
 * @param id the item id
 * @param code the item code
 * @param label the text shown to people
 * @param category the group the item belongs to in a list that has groups (for example OPEN or CLOSED), or null
 * @param active false when the item may no longer be chosen
 */
@NamedInterface("api")
public record MasterItemReference(UUID id, String code, String label, String category, boolean active) {
}
