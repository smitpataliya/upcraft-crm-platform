package com.upcraft.crm.master.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.upcraft.crm.master.entity.MasterItemEntity;

/**
 * Access to the list items of the current workspace. Hibernate and Row-Level Security limit every query to the tenant
 * bound to the transaction; deleted rows are hidden by the entity.
 */
public interface MasterItemRepository extends JpaRepository<MasterItemEntity, UUID> {

    /**
     * Lists all items of one list in display order.
     *
     * @param typeCode the list
     * @return the items, active and inactive
     */
    List<MasterItemEntity> findByTypeCodeOrderBySortOrderAscCodeAsc(String typeCode);

    /**
     * Lists the active (or the inactive) items of one list in display order.
     *
     * @param typeCode the list
     * @param active true for the active items, false for the inactive ones
     * @return the items
     */
    List<MasterItemEntity> findByTypeCodeAndActiveOrderBySortOrderAscCodeAsc(String typeCode, boolean active);

    /**
     * Finds an item by its code within one list.
     *
     * @param typeCode the list
     * @param code the item code
     * @return the item, or empty when the list has no such live item
     */
    Optional<MasterItemEntity> findByTypeCodeAndCode(String typeCode, String code);

    /**
     * Finds an item by its id, only when it belongs to the given list.
     *
     * @param itemId the item
     * @param typeCode the list
     * @return the item, or empty when it does not exist in this workspace or belongs to another list
     */
    Optional<MasterItemEntity> findByIdAndTypeCode(UUID itemId, String typeCode);

    /**
     * Counts the items of one list (active and inactive, not deleted).
     *
     * @param typeCode the list
     * @return the count
     */
    long countByTypeCode(String typeCode);

    /**
     * Counts the active items of one category of one list.
     *
     * @param typeCode the list
     * @param category the workflow category
     * @return the count
     */
    long countByTypeCodeAndCategoryAndActiveTrue(String typeCode, String category);

    /**
     * Lists the items of one category of one list, active and inactive.
     *
     * @param typeCode the list
     * @param category the workflow category
     * @return the items
     */
    List<MasterItemEntity> findByTypeCodeAndCategory(String typeCode, String category);

    /**
     * Finds the highest display order used in one list.
     *
     * @param typeCode the list
     * @return the highest order, or 0 when the list is empty
     */
    @Query("select coalesce(max(masterItem.sortOrder), 0) from MasterItemEntity masterItem "
            + "where masterItem.typeCode = :typeCode")
    int findHighestSortOrder(@Param("typeCode") String typeCode);
}
