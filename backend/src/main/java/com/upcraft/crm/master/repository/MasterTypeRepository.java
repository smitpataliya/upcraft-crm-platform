package com.upcraft.crm.master.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.upcraft.crm.master.entity.MasterTypeEntity;

/**
 * Read access to the list definitions (global, the same for every business).
 */
public interface MasterTypeRepository extends JpaRepository<MasterTypeEntity, String> {

    /**
     * Lists every list definition in screen order.
     *
     * @return the definitions
     */
    List<MasterTypeEntity> findAllByOrderBySortOrderAscCodeAsc();
}
