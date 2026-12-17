package com.upcraft.crm.inquiry.service.impl;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.upcraft.crm.business.service.BusinessReferenceService;
import com.upcraft.crm.inquiry.dto.response.InquiryItemResponseDTO;
import com.upcraft.crm.inquiry.dto.response.InquiryResponseDTO;
import com.upcraft.crm.inquiry.dto.response.InquiryStatusResponseDTO;
import com.upcraft.crm.inquiry.entity.InquiryEntity;
import com.upcraft.crm.inquiry.mapper.InquiryMapper;
import com.upcraft.crm.master.service.MasterItemReference;
import com.upcraft.crm.master.service.MasterItemReferenceService;

/**
 * Turns inquiry rows into response DTOs. The names of the business, the query type and the status are read in two
 * batches for the whole page, never one query per row. Must run inside a transaction of the current workspace.
 */
@Component
public class InquiryResponseAssembler {

    private final BusinessReferenceService businessReferenceService;
    private final MasterItemReferenceService masterItemReferenceService;
    private final InquiryMapper inquiryMapper;

    /**
     * Creates the assembler.
     *
     * @param businessReferenceService reads business names
     * @param masterItemReferenceService reads list items
     * @param inquiryMapper converts a row to its DTO
     */
    public InquiryResponseAssembler(BusinessReferenceService businessReferenceService,
            MasterItemReferenceService masterItemReferenceService, InquiryMapper inquiryMapper) {
        this.businessReferenceService = businessReferenceService;
        this.masterItemReferenceService = masterItemReferenceService;
        this.inquiryMapper = inquiryMapper;
    }

    /**
     * Converts one inquiry.
     *
     * @param inquiryEntity the stored inquiry
     * @return the response DTO
     */
    public InquiryResponseDTO toResponse(InquiryEntity inquiryEntity) {
        return toResponses(List.of(inquiryEntity)).get(0);
    }

    /**
     * Converts a page of inquiries with two batch reads for the names, in the order given.
     *
     * @param inquiryEntities the stored inquiries
     * @return the response DTOs, in the same order
     */
    public List<InquiryResponseDTO> toResponses(List<InquiryEntity> inquiryEntities) {
        Set<UUID> itemIds = new HashSet<>();
        Set<UUID> businessIds = new HashSet<>();
        for (InquiryEntity inquiryEntity : inquiryEntities) {
            itemIds.add(inquiryEntity.getQueryTypeItemId());
            itemIds.add(inquiryEntity.getStatusItemId());
            if (inquiryEntity.getBusinessId() != null) {
                businessIds.add(inquiryEntity.getBusinessId());
            }
        }
        Map<UUID, MasterItemReference> itemsById = masterItemReferenceService.findItems(itemIds);
        Map<UUID, String> businessNamesById = businessReferenceService.findNames(businessIds);
        return inquiryEntities.stream()
                .map(inquiryEntity -> inquiryMapper.toResponse(inquiryEntity,
                        businessNamesById.get(inquiryEntity.getBusinessId()),
                        describeQueryType(itemsById.get(inquiryEntity.getQueryTypeItemId()),
                                inquiryEntity.getQueryTypeItemId()),
                        describeStatus(itemsById.get(inquiryEntity.getStatusItemId()),
                                inquiryEntity.getStatusItemId())))
                .toList();
    }

    /**
     * Describes a query type item; an item that cannot be read (the foreign key rules this out) shows as its id only.
     */
    private InquiryItemResponseDTO describeQueryType(MasterItemReference queryTypeItem, UUID queryTypeItemId) {
        if (queryTypeItem == null) {
            return new InquiryItemResponseDTO(queryTypeItemId, null, null);
        }
        return new InquiryItemResponseDTO(queryTypeItem.id(), queryTypeItem.code(), queryTypeItem.label());
    }

    /**
     * Describes a status item; an item that cannot be read (the foreign key rules this out) shows as its id only.
     */
    private InquiryStatusResponseDTO describeStatus(MasterItemReference statusItem, UUID statusItemId) {
        if (statusItem == null) {
            return new InquiryStatusResponseDTO(statusItemId, null, null, null);
        }
        return new InquiryStatusResponseDTO(statusItem.id(), statusItem.code(), statusItem.label(),
                statusItem.category());
    }
}
