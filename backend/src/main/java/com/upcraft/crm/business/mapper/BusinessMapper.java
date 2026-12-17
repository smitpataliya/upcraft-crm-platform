package com.upcraft.crm.business.mapper;

import org.mapstruct.Mapper;

import com.upcraft.crm.business.dto.response.BusinessResponseDTO;
import com.upcraft.crm.business.entity.BusinessEntity;

/**
 * Converts a business row into its response DTO (MapStruct generates the code).
 */
@Mapper
public interface BusinessMapper {

    /**
     * Converts one business.
     *
     * @param businessEntity the stored business
     * @return the response DTO
     */
    BusinessResponseDTO toResponse(BusinessEntity businessEntity);
}
