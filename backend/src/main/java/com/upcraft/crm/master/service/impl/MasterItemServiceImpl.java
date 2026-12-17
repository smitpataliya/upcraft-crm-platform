package com.upcraft.crm.master.service.impl;

import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.upcraft.crm.audit.enums.AuditAction;
import com.upcraft.crm.audit.enums.AuditEntityType;
import com.upcraft.crm.audit.service.AuditLogService;
import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.enums.RecordStatus;
import com.upcraft.crm.common.exception.BadRequestException;
import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.common.exception.NotFoundException;
import com.upcraft.crm.common.persistence.TenantAdvisoryLockRepository;
import com.upcraft.crm.common.util.TextCleaner;
import com.upcraft.crm.master.config.CrmMasterProperties;
import com.upcraft.crm.master.dto.request.CreateMasterItemRequestDTO;
import com.upcraft.crm.master.dto.request.ReorderMasterItemsRequestDTO;
import com.upcraft.crm.master.dto.request.UpdateMasterItemRequestDTO;
import com.upcraft.crm.master.dto.response.MasterItemResponseDTO;
import com.upcraft.crm.master.dto.response.MasterTypeResponseDTO;
import com.upcraft.crm.master.entity.MasterItemEntity;
import com.upcraft.crm.master.entity.MasterTypeEntity;
import com.upcraft.crm.master.mapper.MasterMapper;
import com.upcraft.crm.master.repository.MasterItemRepository;
import com.upcraft.crm.master.repository.MasterTypeRepository;
import com.upcraft.crm.master.service.MasterItemService;
import com.upcraft.crm.master.service.MasterUsageCounter;

/**
 * Maintenance of the list items (ADR-0016). Every write runs in one transaction bound to the workspace, takes a lock
 * that makes the writes of one list take turns (so the code check, the size limit and the "last item of a category"
 * check cannot be passed by two requests at once), is checked against the version the editor loaded, and writes its
 * audit entry in the same transaction. The audit entry names fields and codes, never labels.
 */
@Service
public class MasterItemServiceImpl implements MasterItemService {

    private static final String LIST_LOCK_PURPOSE_PREFIX = "crm.master.items.";
    private static final int SORT_ORDER_STEP = 10;

    private final MasterTypeRepository masterTypeRepository;
    private final MasterItemRepository masterItemRepository;
    private final MasterMapper masterMapper;
    private final MasterItemRules masterItemRules;
    private final MasterItemUpdater masterItemUpdater;
    private final ObjectProvider<MasterUsageCounter> masterUsageCounters;
    private final AuditLogService auditLogService;
    private final CrmMasterProperties crmMasterProperties;
    private final TenantAdvisoryLockRepository tenantAdvisoryLockRepository;
    private final Clock applicationClock;
    private final TransactionTemplate readOnlyTransactionTemplate;
    private final TransactionTemplate writeTransactionTemplate;

    /**
     * Creates the service.
     *
     * @param masterTypeRepository reads the list definitions
     * @param masterItemRepository reads and writes the items
     * @param masterMapper converts rows to response DTOs
     * @param masterItemRules checks category and colour against the list
     * @param masterItemUpdater applies an edit to an item
     * @param masterUsageCounters the counters of the modules that use lists (none exist yet)
     * @param auditLogService records every change
     * @param crmMasterProperties holds the size limit of a list
     * @param tenantAdvisoryLockRepository makes the writes of one list take turns
     * @param applicationClock the application clock
     * @param platformTransactionManager the tenant-aware transaction manager
     */
    public MasterItemServiceImpl(MasterTypeRepository masterTypeRepository, MasterItemRepository masterItemRepository,
            MasterMapper masterMapper, MasterItemRules masterItemRules, MasterItemUpdater masterItemUpdater,
            ObjectProvider<MasterUsageCounter> masterUsageCounters, AuditLogService auditLogService,
            CrmMasterProperties crmMasterProperties, TenantAdvisoryLockRepository tenantAdvisoryLockRepository,
            Clock applicationClock, PlatformTransactionManager platformTransactionManager) {
        this.masterTypeRepository = masterTypeRepository;
        this.masterItemRepository = masterItemRepository;
        this.masterMapper = masterMapper;
        this.masterItemRules = masterItemRules;
        this.masterItemUpdater = masterItemUpdater;
        this.masterUsageCounters = masterUsageCounters;
        this.auditLogService = auditLogService;
        this.crmMasterProperties = crmMasterProperties;
        this.tenantAdvisoryLockRepository = tenantAdvisoryLockRepository;
        this.applicationClock = applicationClock;
        this.readOnlyTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.readOnlyTransactionTemplate.setReadOnly(true);
        this.writeTransactionTemplate = new TransactionTemplate(platformTransactionManager);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<MasterTypeResponseDTO> listTypes() {
        return readOnlyTransactionTemplate.execute(transactionStatus -> masterTypeRepository
                .findAllByOrderBySortOrderAscCodeAsc().stream().map(masterMapper::toTypeResponse).toList());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<MasterItemResponseDTO> listItems(String typeCode, Boolean active) {
        return readOnlyTransactionTemplate.execute(transactionStatus -> {
            loadType(typeCode);
            List<MasterItemEntity> foundItems = active == null
                    ? masterItemRepository.findByTypeCodeOrderBySortOrderAscCodeAsc(typeCode)
                    : masterItemRepository.findByTypeCodeAndActiveOrderBySortOrderAscCodeAsc(typeCode, active);
            return foundItems.stream().map(masterMapper::toItemResponse).toList();
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public MasterItemResponseDTO createItem(String typeCode, CreateMasterItemRequestDTO createMasterItemRequestDTO,
            UUID actorUserId, UUID tenantId) {
        return executeWrite(() -> {
            MasterTypeEntity masterTypeEntity = loadType(typeCode);
            lockList(typeCode, tenantId);
            if (masterItemRepository.countByTypeCode(typeCode) >= crmMasterProperties.maxItemsPerType()) {
                throw new ConflictException(ErrorCode.MASTER_ITEM_LIMIT_REACHED, "List full. type=" + typeCode);
            }
            String code = masterItemRules.resolveCode(createMasterItemRequestDTO.code(),
                    createMasterItemRequestDTO.label());
            assertCodeFree(typeCode, code, null);
            String category = TextCleaner.optional(createMasterItemRequestDTO.category());
            String color = masterItemRules.cleanColor(createMasterItemRequestDTO.color());
            masterItemRules.validateCategoryAndColor(masterTypeEntity, category, color);
            MasterItemEntity masterItemEntity = new MasterItemEntity();
            masterItemEntity.setTypeCode(typeCode);
            masterItemEntity.setCode(code);
            masterItemEntity.setLabel(TextCleaner.required(createMasterItemRequestDTO.label()));
            masterItemEntity.setCategory(category);
            masterItemEntity.setColor(color);
            masterItemEntity.setSortOrder(createMasterItemRequestDTO.sortOrder() != null
                    ? createMasterItemRequestDTO.sortOrder()
                    : masterItemRepository.findHighestSortOrder(typeCode) + SORT_ORDER_STEP);
            MasterItemEntity savedItem = masterItemRepository.saveAndFlush(masterItemEntity);
            recordItemAudit(tenantId, actorUserId, AuditAction.MASTER_ITEM_CREATED, savedItem, List.of());
            return masterMapper.toItemResponse(savedItem);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public MasterItemResponseDTO updateItem(String typeCode, UUID itemId,
            UpdateMasterItemRequestDTO updateMasterItemRequestDTO, UUID actorUserId, UUID tenantId) {
        return executeWrite(() -> {
            MasterTypeEntity masterTypeEntity = loadType(typeCode);
            lockList(typeCode, tenantId);
            MasterItemEntity masterItemEntity = loadItem(typeCode, itemId);
            if (!Objects.equals(masterItemEntity.getVersion(), updateMasterItemRequestDTO.version())) {
                throw new ConflictException(ErrorCode.MASTER_ITEM_VERSION_CONFLICT,
                        "Outdated item version. itemId=" + itemId);
            }
            List<String> changedFields = masterItemUpdater.apply(masterTypeEntity, masterItemEntity,
                    updateMasterItemRequestDTO);
            if (changedFields.isEmpty()) {
                return masterMapper.toItemResponse(masterItemEntity);
            }
            MasterItemEntity savedItem = masterItemRepository.saveAndFlush(masterItemEntity);
            recordItemAudit(tenantId, actorUserId, AuditAction.MASTER_ITEM_UPDATED, savedItem, changedFields);
            return masterMapper.toItemResponse(savedItem);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public MasterItemResponseDTO setActive(String typeCode, UUID itemId, boolean active, UUID actorUserId,
            UUID tenantId) {
        return executeWrite(() -> {
            MasterTypeEntity masterTypeEntity = loadType(typeCode);
            lockList(typeCode, tenantId);
            MasterItemEntity masterItemEntity = loadItem(typeCode, itemId);
            if (masterItemEntity.isActive() == active) {
                return masterMapper.toItemResponse(masterItemEntity);
            }
            if (!active) {
                assertNotLastActiveInCategory(masterTypeEntity, masterItemEntity);
            }
            masterItemEntity.setActive(active);
            MasterItemEntity savedItem = masterItemRepository.saveAndFlush(masterItemEntity);
            recordItemAudit(tenantId, actorUserId,
                    active ? AuditAction.MASTER_ITEM_ACTIVATED : AuditAction.MASTER_ITEM_DEACTIVATED, savedItem,
                    List.of());
            return masterMapper.toItemResponse(savedItem);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<MasterItemResponseDTO> reorder(String typeCode,
            ReorderMasterItemsRequestDTO reorderMasterItemsRequestDTO, UUID actorUserId, UUID tenantId) {
        return executeWrite(() -> {
            loadType(typeCode);
            lockList(typeCode, tenantId);
            List<MasterItemEntity> orderedItems = applyOrder(typeCode,
                    masterItemRepository.findByTypeCodeOrderBySortOrderAscCodeAsc(typeCode),
                    reorderMasterItemsRequestDTO.orderedItemIds());
            masterItemRepository.saveAllAndFlush(orderedItems);
            auditLogService.record(tenantId, actorUserId, AuditAction.MASTER_ITEMS_REORDERED, AuditEntityType.TENANT,
                    tenantId, Map.of("typeCode", typeCode));
            return orderedItems.stream().map(masterMapper::toItemResponse).toList();
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public void deleteItem(String typeCode, UUID itemId, UUID actorUserId, UUID tenantId) {
        executeWrite(() -> {
            MasterTypeEntity masterTypeEntity = loadType(typeCode);
            lockList(typeCode, tenantId);
            MasterItemEntity masterItemEntity = loadItem(typeCode, itemId);
            if (masterItemEntity.isSystemItem()) {
                throw new ConflictException(ErrorCode.MASTER_ITEM_SYSTEM_LOCKED,
                        "System item cannot be deleted. itemId=" + itemId);
            }
            if (isInUse(typeCode, itemId)) {
                throw new ConflictException(ErrorCode.MASTER_ITEM_IN_USE, "Item is in use. itemId=" + itemId);
            }
            if (masterItemEntity.isActive()) {
                assertNotLastActiveInCategory(masterTypeEntity, masterItemEntity);
            }
            masterItemEntity.setStatus(RecordStatus.DELETED);
            masterItemEntity.setDeletedAt(applicationClock.instant());
            masterItemEntity.setDeletedBy(actorUserId.toString());
            masterItemRepository.saveAndFlush(masterItemEntity);
            recordItemAudit(tenantId, actorUserId, AuditAction.MASTER_ITEM_DELETED, masterItemEntity, List.of());
            return null;
        });
    }

    /**
     * Runs a change in one write transaction and turns a lost optimistic-lock race into the 409 the editor expects.
     */
    private <ResultType> ResultType executeWrite(Supplier<ResultType> masterChange) {
        try {
            return writeTransactionTemplate.execute(transactionStatus -> masterChange.get());
        } catch (ObjectOptimisticLockingFailureException lostRace) {
            throw new ConflictException(ErrorCode.MASTER_ITEM_VERSION_CONFLICT, "List item changed concurrently");
        }
    }

    /**
     * Finds a list definition; an unknown code is "not found".
     */
    private MasterTypeEntity loadType(String typeCode) {
        return masterTypeRepository.findById(typeCode).orElseThrow(() -> new NotFoundException(
                ErrorCode.MASTER_TYPE_NOT_FOUND, "No such list. type=" + typeCode));
    }

    /**
     * Finds an item of the current workspace in the given list; an item of another list or workspace is "not
     * found" too.
     */
    private MasterItemEntity loadItem(String typeCode, UUID itemId) {
        return masterItemRepository.findByIdAndTypeCode(itemId, typeCode).orElseThrow(() -> new NotFoundException(
                ErrorCode.RESOURCE_NOT_FOUND, "No such list item. itemId=" + itemId));
    }

    /**
     * Makes the writes of one list in one workspace take turns until the transaction ends.
     */
    private void lockList(String typeCode, UUID tenantId) {
        tenantAdvisoryLockRepository.acquireUntilTransactionEnds(LIST_LOCK_PURPOSE_PREFIX + typeCode, tenantId);
    }

    /**
     * Refuses a code that another live item of the list already holds.
     */
    private void assertCodeFree(String typeCode, String code, UUID ownItemId) {
        boolean takenByOther = masterItemRepository.findByTypeCodeAndCode(typeCode, code)
                .filter(foundItem -> !foundItem.getId().equals(ownItemId)).isPresent();
        if (takenByOther) {
            throw new ConflictException(ErrorCode.MASTER_ITEM_CODE_TAKEN,
                    "Item code taken. type=" + typeCode + ", code=" + code);
        }
    }

    /**
     * Gives the items of a list the display order of the given ids (step 10, so a later insert has room) and returns
     * the items in that order. The ids must be exactly the items of the list.
     */
    private List<MasterItemEntity> applyOrder(String typeCode, List<MasterItemEntity> listItems,
            List<UUID> orderedItemIds) {
        Map<UUID, MasterItemEntity> itemsById = new HashMap<>();
        listItems.forEach(listItem -> itemsById.put(listItem.getId(), listItem));
        if (orderedItemIds.size() != itemsById.size() || !itemsById.keySet().containsAll(orderedItemIds)) {
            throw new BadRequestException(ErrorCode.VALIDATION_FAILED,
                    "The ids must be exactly the items of the list. type=" + typeCode);
        }
        List<MasterItemEntity> orderedItems = new ArrayList<>();
        for (int position = 0; position < orderedItemIds.size(); position++) {
            MasterItemEntity orderedItem = itemsById.get(orderedItemIds.get(position));
            orderedItem.setSortOrder((position + 1) * SORT_ORDER_STEP);
            orderedItems.add(orderedItem);
        }
        return orderedItems;
    }

    /**
     * For a list with categories, refuses to take the last active item out of a category (the workflow needs at
     * least one item of every category).
     */
    private void assertNotLastActiveInCategory(MasterTypeEntity masterTypeEntity, MasterItemEntity masterItemEntity) {
        if (masterTypeEntity.isCategoryRequired() && masterItemEntity.getCategory() != null
                && masterItemRepository.countByTypeCodeAndCategoryAndActiveTrue(masterTypeEntity.getCode(),
                        masterItemEntity.getCategory()) <= 1) {
            throw new ConflictException(ErrorCode.MASTER_ITEM_LAST_IN_CATEGORY,
                    "Last active item of its category. itemId=" + masterItemEntity.getId());
        }
    }

    /**
     * Asks every counter registered for the list whether a record still refers to the item.
     */
    private boolean isInUse(String typeCode, UUID itemId) {
        return masterUsageCounters.orderedStream()
                .filter(masterUsageCounter -> masterUsageCounter.typeCode().equals(typeCode))
                .anyMatch(masterUsageCounter -> masterUsageCounter.countUsage(itemId) > 0);
    }

    /**
     * Writes the audit entry of one item change: the list, the item code and the changed field names.
     */
    private void recordItemAudit(UUID tenantId, UUID actorUserId, AuditAction auditAction,
            MasterItemEntity masterItemEntity, List<String> changedFields) {
        Map<String, Object> details = changedFields.isEmpty()
                ? Map.of("typeCode", masterItemEntity.getTypeCode(), "code", masterItemEntity.getCode())
                : Map.of("typeCode", masterItemEntity.getTypeCode(), "code", masterItemEntity.getCode(),
                        "fields", changedFields);
        auditLogService.record(tenantId, actorUserId, auditAction, AuditEntityType.MASTER_ITEM,
                masterItemEntity.getId(), details);
    }
}
