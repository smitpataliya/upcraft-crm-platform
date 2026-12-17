package com.upcraft.crm.inquiry.service.impl;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.upcraft.crm.inquiry.InquiryConstants;
import com.upcraft.crm.master.service.MasterItemReference;
import com.upcraft.crm.master.service.MasterItemReferenceService;

/**
 * Answers the questions the inquiry rules ask about statuses: which item is the system status with a given code, what
 * group a status belongs to, and whether an inquiry with that status still accepts new activity. Reads the master
 * list through its public interface; the rules use codes and groups, never labels. Must run inside a transaction of
 * the current workspace.
 */
@Component
public class InquiryStatusResolver {

    private final MasterItemReferenceService masterItemReferenceService;

    /**
     * Creates the resolver.
     *
     * @param masterItemReferenceService reads list items
     */
    public InquiryStatusResolver(MasterItemReferenceService masterItemReferenceService) {
        this.masterItemReferenceService = masterItemReferenceService;
    }

    /**
     * Finds a system status by its code (the codes of system items are locked, so they always exist).
     *
     * @param statusCode NEW, ASSIGNED or CLOSED
     * @return the status item
     * @throws IllegalStateException when the workspace has no such item, which means its lists were not seeded
     */
    public MasterItemReference requireSystemStatus(String statusCode) {
        return masterItemReferenceService.findItemByCode(InquiryConstants.STATUS_LIST_CODE, statusCode)
                .orElseThrow(() -> new IllegalStateException("Inquiry status list has no item " + statusCode));
    }

    /**
     * Finds the status item an inquiry holds, active or not.
     *
     * @param statusItemId the status item id stored on the inquiry
     * @return the status item
     * @throws IllegalStateException when the item is missing, which the database's foreign key rules out
     */
    public MasterItemReference requireStatus(UUID statusItemId) {
        MasterItemReference statusItem = masterItemReferenceService.findItems(List.of(statusItemId)).get(statusItemId);
        if (statusItem == null) {
            throw new IllegalStateException("Inquiry status item is missing. statusItemId=" + statusItemId);
        }
        return statusItem;
    }

    /**
     * Tells whether an inquiry with this status still accepts changes and new notes, follow-ups and conversations: it
     * does unless its status is in the CLOSED or CONVERTED group.
     *
     * @param statusItemId the status item id stored on the inquiry
     * @return true while the inquiry is open for work
     */
    public boolean acceptsActivity(UUID statusItemId) {
        String category = requireStatus(statusItemId).category();
        return !InquiryConstants.CATEGORY_CLOSED.equals(category)
                && !InquiryConstants.CATEGORY_CONVERTED.equals(category);
    }
}
