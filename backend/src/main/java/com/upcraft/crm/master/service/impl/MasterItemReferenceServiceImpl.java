package com.upcraft.crm.master.service.impl;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.upcraft.crm.master.entity.MasterItemEntity;
import com.upcraft.crm.master.repository.MasterItemRepository;
import com.upcraft.crm.master.service.MasterItemReference;
import com.upcraft.crm.master.service.MasterItemReferenceService;

/**
 * Answers other modules' questions about list items. Runs inside the caller's transaction, which is bound to the
 * workspace, so the tenant filter and Row-Level Security apply.
 */
@Service
public class MasterItemReferenceServiceImpl implements MasterItemReferenceService {

    private final MasterItemRepository masterItemRepository;

    /**
     * Creates the service.
     *
     * @param masterItemRepository reads list items
     */
    public MasterItemReferenceServiceImpl(MasterItemRepository masterItemRepository) {
        this.masterItemRepository = masterItemRepository;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<MasterItemReference> findActiveItem(String typeCode, UUID itemId) {
        return masterItemRepository.findByIdAndTypeCode(itemId, typeCode)
                .filter(MasterItemEntity::isActive)
                .map(this::toReference);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Map<UUID, MasterItemReference> findItems(Collection<UUID> itemIds) {
        Map<UUID, MasterItemReference> referencesById = new HashMap<>();
        if (itemIds.isEmpty()) {
            return referencesById;
        }
        masterItemRepository.findAllById(itemIds)
                .forEach(masterItemEntity -> referencesById.put(masterItemEntity.getId(), toReference(masterItemEntity)));
        return referencesById;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Optional<MasterItemReference> findItemByCode(String typeCode, String itemCode) {
        return masterItemRepository.findByTypeCodeAndCode(typeCode, itemCode).map(this::toReference);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<UUID> findItemIdsByCategory(String typeCode, String category) {
        return masterItemRepository.findByTypeCodeAndCategory(typeCode, category).stream()
                .map(MasterItemEntity::getId).toList();
    }

    /**
     * Converts a stored item into what other modules see.
     */
    private MasterItemReference toReference(MasterItemEntity masterItemEntity) {
        return new MasterItemReference(masterItemEntity.getId(), masterItemEntity.getCode(),
                masterItemEntity.getLabel(), masterItemEntity.getCategory(), masterItemEntity.isActive());
    }
}
