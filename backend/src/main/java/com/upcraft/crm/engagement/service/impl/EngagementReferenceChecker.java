package com.upcraft.crm.engagement.service.impl;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.BadRequestException;
import com.upcraft.crm.contact.service.ContactReference;
import com.upcraft.crm.contact.service.ContactReferenceService;
import com.upcraft.crm.iam.service.MemberReferenceService;
import com.upcraft.crm.master.service.MasterItemReferenceService;

/**
 * Checks the ids a request names (list items, contacts, people) against the current workspace before anything is
 * stored, so a bad id gives a clear 400 instead of a database error. The database refuses them too (composite foreign
 * keys); these checks are the friendly front of that rule. Must run inside a transaction of the current workspace.
 */
@Component
public class EngagementReferenceChecker {

    private final MasterItemReferenceService masterItemReferenceService;
    private final ContactReferenceService contactReferenceService;
    private final MemberReferenceService memberReferenceService;

    /**
     * Creates the checker.
     *
     * @param masterItemReferenceService finds list items
     * @param contactReferenceService finds contacts
     * @param memberReferenceService finds active members
     */
    public EngagementReferenceChecker(MasterItemReferenceService masterItemReferenceService,
            ContactReferenceService contactReferenceService, MemberReferenceService memberReferenceService) {
        this.masterItemReferenceService = masterItemReferenceService;
        this.contactReferenceService = contactReferenceService;
        this.memberReferenceService = memberReferenceService;
    }

    /**
     * Requires an item of the given list that exists here and is active.
     *
     * @param typeCode the list the item must belong to
     * @param itemId the item
     * @throws BadRequestException when the item does not exist here, belongs to another list, or is inactive
     */
    public void requireActiveItem(String typeCode, UUID itemId) {
        if (masterItemReferenceService.findActiveItem(typeCode, itemId).isEmpty()) {
            throw new BadRequestException(ErrorCode.ENGAGEMENT_MASTER_ITEM_INVALID,
                    "List item not usable. typeCode=" + typeCode + ", itemId=" + itemId);
        }
    }

    /**
     * Requires an active item, unless the entry already uses exactly this item: an old entry keeps the item it was
     * saved with even after the item was deactivated.
     *
     * @param typeCode the list the item must belong to
     * @param itemId the item the request names
     * @param currentItemId the item the entry has now, or null
     * @throws BadRequestException when the item changed and the new one is not usable
     */
    public void requireActiveItemIfChanged(String typeCode, UUID itemId, UUID currentItemId) {
        if (!itemId.equals(currentItemId)) {
            requireActiveItem(typeCode, itemId);
        }
    }

    /**
     * Requires an item when one is named; a null id means "none" and is accepted.
     *
     * @param typeCode the list the item must belong to
     * @param itemIdOrNull the item, or null
     * @param currentItemIdOrNull the item the entry has now, or null
     * @throws BadRequestException when an item is named, changed, and not usable
     */
    public void requireOptionalActiveItemIfChanged(String typeCode, UUID itemIdOrNull, UUID currentItemIdOrNull) {
        if (itemIdOrNull != null) {
            requireActiveItemIfChanged(typeCode, itemIdOrNull, currentItemIdOrNull);
        }
    }

    /**
     * Requires every contact to exist in the current workspace.
     *
     * @param contactIds the contacts a request names
     * @throws BadRequestException when any of them does not exist here
     */
    public void requireContacts(Set<UUID> contactIds) {
        if (contactIds.isEmpty()) {
            return;
        }
        Map<UUID, ContactReference> foundContacts = contactReferenceService.findContacts(contactIds);
        if (!foundContacts.keySet().containsAll(contactIds)) {
            throw new BadRequestException(ErrorCode.ENGAGEMENT_CONTACT_INVALID,
                    "A contact does not exist in this workspace. requested=" + contactIds.size()
                            + ", found=" + foundContacts.size());
        }
    }

    /**
     * Requires a person who is an active member of the current workspace.
     *
     * @param userId the person
     * @throws BadRequestException when the person is not an active member here
     */
    public void requireActiveMember(UUID userId) {
        if (!memberReferenceService.isActiveMember(userId)) {
            throw new BadRequestException(ErrorCode.ENGAGEMENT_ASSIGNEE_INVALID,
                    "Person is not an active member. userId=" + userId);
        }
    }
}
