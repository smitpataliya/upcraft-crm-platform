package com.upcraft.crm.master.service.impl;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.upcraft.crm.audit.enums.AuditAction;
import com.upcraft.crm.audit.enums.AuditEntityType;
import com.upcraft.crm.audit.service.AuditLogService;
import com.upcraft.crm.master.entity.MasterItemEntity;
import com.upcraft.crm.master.entity.MasterTypeDefaultItemEntity;
import com.upcraft.crm.master.repository.MasterItemRepository;
import com.upcraft.crm.master.repository.MasterTypeDefaultItemRepository;
import com.upcraft.crm.master.service.MasterSeedService;

/**
 * Adds the missing system items to one workspace. It runs inside the caller's transaction, which is bound to the
 * workspace: Hibernate stamps the workspace on every new row and Row-Level Security checks it again.
 */
@Service
public class MasterSeedServiceImpl implements MasterSeedService {

    private static final String KEY_SEPARATOR = "|";

    private final MasterTypeDefaultItemRepository masterTypeDefaultItemRepository;
    private final MasterItemRepository masterItemRepository;
    private final AuditLogService auditLogService;

    /**
     * Creates the service.
     *
     * @param masterTypeDefaultItemRepository reads the system items every workspace gets
     * @param masterItemRepository reads and writes the workspace's items
     * @param auditLogService records the seed
     */
    public MasterSeedServiceImpl(MasterTypeDefaultItemRepository masterTypeDefaultItemRepository,
            MasterItemRepository masterItemRepository, AuditLogService auditLogService) {
        this.masterTypeDefaultItemRepository = masterTypeDefaultItemRepository;
        this.masterItemRepository = masterItemRepository;
        this.auditLogService = auditLogService;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int seedMissingItems(UUID tenantId) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Seeding the master lists needs the caller's transaction");
        }
        Set<String> existingKeys = new HashSet<>();
        masterItemRepository.findAll().forEach(
                masterItemEntity -> existingKeys.add(keyOf(masterItemEntity.getTypeCode(), masterItemEntity.getCode())));
        List<MasterItemEntity> missingItems = masterTypeDefaultItemRepository.findAllByOrderByTypeCodeAscSortOrderAsc()
                .stream()
                .filter(defaultItem -> !existingKeys.contains(keyOf(defaultItem.getTypeCode(), defaultItem.getCode())))
                .map(this::toSystemItem)
                .toList();
        if (missingItems.isEmpty()) {
            return 0;
        }
        masterItemRepository.saveAllAndFlush(missingItems);
        auditLogService.record(tenantId, null, AuditAction.MASTER_ITEMS_SEEDED, AuditEntityType.TENANT, tenantId,
                Map.of("count", missingItems.size()));
        return missingItems.size();
    }

    /**
     * Builds the workspace's copy of one system item definition.
     */
    private MasterItemEntity toSystemItem(MasterTypeDefaultItemEntity defaultItem) {
        MasterItemEntity masterItemEntity = new MasterItemEntity();
        masterItemEntity.setTypeCode(defaultItem.getTypeCode());
        masterItemEntity.setCode(defaultItem.getCode());
        masterItemEntity.setLabel(defaultItem.getLabel());
        masterItemEntity.setCategory(defaultItem.getCategory());
        masterItemEntity.setColor(defaultItem.getColor());
        masterItemEntity.setSortOrder(defaultItem.getSortOrder());
        masterItemEntity.setSystemItem(true);
        return masterItemEntity;
    }

    /**
     * The list and the code together, as one comparable text.
     */
    private String keyOf(String typeCode, String code) {
        return typeCode + KEY_SEPARATOR + code;
    }
}
