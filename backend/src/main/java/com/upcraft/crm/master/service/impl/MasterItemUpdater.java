package com.upcraft.crm.master.service.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Component;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.common.util.TextCleaner;
import com.upcraft.crm.master.dto.request.UpdateMasterItemRequestDTO;
import com.upcraft.crm.master.entity.MasterItemEntity;
import com.upcraft.crm.master.entity.MasterTypeEntity;
import com.upcraft.crm.master.repository.MasterItemRepository;

/**
 * Applies an edit to a list item: cleans the fields, enforces the system-item lock and the code rule, and reports
 * which fields changed. It runs inside the caller's write transaction.
 */
@Component
class MasterItemUpdater {

    private final MasterItemRepository masterItemRepository;
    private final MasterItemRules masterItemRules;

    /**
     * Creates the updater.
     *
     * @param masterItemRepository finds the item that may already hold a code
     * @param masterItemRules checks category and colour against the list
     */
    MasterItemUpdater(MasterItemRepository masterItemRepository, MasterItemRules masterItemRules) {
        this.masterItemRepository = masterItemRepository;
        this.masterItemRules = masterItemRules;
    }

    /**
     * Copies the cleaned fields onto the item and returns the names of the fields that changed. A system item's code
     * and category may not change.
     *
     * @param masterTypeEntity the item's list
     * @param masterItemEntity the item, changed in place
     * @param updateMasterItemRequestDTO the new field values
     * @return the changed field names; empty when nothing changed
     * @throws ConflictException when a system item's code or category would change, or the new code is taken
     */
    List<String> apply(MasterTypeEntity masterTypeEntity, MasterItemEntity masterItemEntity,
            UpdateMasterItemRequestDTO updateMasterItemRequestDTO) {
        String newCode = TextCleaner.required(updateMasterItemRequestDTO.code());
        String newLabel = TextCleaner.required(updateMasterItemRequestDTO.label());
        String newCategory = TextCleaner.optional(updateMasterItemRequestDTO.category());
        String newColor = masterItemRules.cleanColor(updateMasterItemRequestDTO.color());
        boolean codeChanged = !masterItemEntity.getCode().equals(newCode);
        boolean categoryChanged = !Objects.equals(masterItemEntity.getCategory(), newCategory);
        if (masterItemEntity.isSystemItem() && (codeChanged || categoryChanged)) {
            throw new ConflictException(ErrorCode.MASTER_ITEM_SYSTEM_LOCKED,
                    "System item code or category is locked. itemId=" + masterItemEntity.getId());
        }
        if (codeChanged) {
            assertCodeFree(masterItemEntity, newCode);
        }
        masterItemRules.validateCategoryAndColor(masterTypeEntity, newCategory, newColor);
        List<String> changedFields = new ArrayList<>();
        collectChange(changedFields, "code", masterItemEntity.getCode(), newCode);
        collectChange(changedFields, "label", masterItemEntity.getLabel(), newLabel);
        collectChange(changedFields, "category", masterItemEntity.getCategory(), newCategory);
        collectChange(changedFields, "color", masterItemEntity.getColor(), newColor);
        collectChange(changedFields, "sortOrder", masterItemEntity.getSortOrder(),
                updateMasterItemRequestDTO.sortOrder());
        masterItemEntity.setCode(newCode);
        masterItemEntity.setLabel(newLabel);
        masterItemEntity.setCategory(newCategory);
        masterItemEntity.setColor(newColor);
        masterItemEntity.setSortOrder(updateMasterItemRequestDTO.sortOrder());
        return changedFields;
    }

    /**
     * Refuses a code that another live item of the same list already holds.
     */
    private void assertCodeFree(MasterItemEntity masterItemEntity, String newCode) {
        boolean takenByOther = masterItemRepository.findByTypeCodeAndCode(masterItemEntity.getTypeCode(), newCode)
                .filter(foundItem -> !foundItem.getId().equals(masterItemEntity.getId())).isPresent();
        if (takenByOther) {
            throw new ConflictException(ErrorCode.MASTER_ITEM_CODE_TAKEN, "Item code taken. type="
                    + masterItemEntity.getTypeCode() + ", code=" + newCode);
        }
    }

    /**
     * Adds the field name to the list when the value changed.
     */
    private void collectChange(List<String> changedFields, String fieldName, Object before, Object after) {
        if (!Objects.equals(before, after)) {
            changedFields.add(fieldName);
        }
    }
}
