package com.upcraft.crm.inquiry.mapper;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.upcraft.crm.inquiry.dto.response.InquiryItemResponseDTO;
import com.upcraft.crm.inquiry.dto.response.InquiryResponseDTO;
import com.upcraft.crm.inquiry.dto.response.InquiryStatusResponseDTO;
import com.upcraft.crm.inquiry.entity.InquiryEntity;

/**
 * Converts an inquiry row, with the names the row only holds ids for, into its response DTO (MapStruct generates the
 * code).
 */
@Mapper
public interface InquiryMapper {

    /**
     * Converts one inquiry.
     *
     * @param inquiryEntity the stored inquiry
     * @param businessName the linked business's name, or null
     * @param queryTypeItem the inquiry's query type
     * @param statusItem the inquiry's status
     * @return the response DTO
     */
    @Mapping(target = "id", source = "inquiryEntity.id")
    @Mapping(target = "businessName", source = "businessName")
    @Mapping(target = "queryType", source = "queryTypeItem")
    @Mapping(target = "status", source = "statusItem")
    InquiryResponseDTO toResponse(InquiryEntity inquiryEntity, String businessName,
            InquiryItemResponseDTO queryTypeItem, InquiryStatusResponseDTO statusItem);
}
