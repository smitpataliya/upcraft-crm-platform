package com.upcraft.crm.master.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.upcraft.crm.master.entity.MasterTypeDefaultItemEntity;

/**
 * Read access to the system items every business gets.
 */
public interface MasterTypeDefaultItemRepository extends JpaRepository<MasterTypeDefaultItemEntity, UUID> {

    /**
     * Lists every system item definition, list by list in display order.
     *
     * @return the definitions
     */
    List<MasterTypeDefaultItemEntity> findAllByOrderByTypeCodeAscSortOrderAsc();
}
