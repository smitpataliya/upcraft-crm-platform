package com.upcraft.crm.master.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.upcraft.crm.master.dto.response.MasterItemResponseDTO;
import com.upcraft.crm.master.dto.response.MasterTypeResponseDTO;
import com.upcraft.crm.master.entity.MasterItemEntity;
import com.upcraft.crm.master.entity.MasterTypeEntity;

/**
 * Converts list definitions and items into their response DTOs (MapStruct generates the code).
 */
@Mapper
public interface MasterMapper {

    /**
     * Converts one list definition.
     *
     * @param masterTypeEntity the stored definition
     * @return the response DTO
     */
    MasterTypeResponseDTO toTypeResponse(MasterTypeEntity masterTypeEntity);

    /**
     * Converts one item.
     *
     * @param masterItemEntity the stored item
     * @return the response DTO
     */
    @Mapping(target = "system", source = "systemItem")
    MasterItemResponseDTO toItemResponse(MasterItemEntity masterItemEntity);
}
