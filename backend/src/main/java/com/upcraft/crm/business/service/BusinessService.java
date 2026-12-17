package com.upcraft.crm.business.service;

import java.util.UUID;

import com.upcraft.crm.business.dto.request.CreateBusinessRequestDTO;
import com.upcraft.crm.business.dto.request.UpdateBusinessRequestDTO;
import com.upcraft.crm.business.dto.response.BusinessResponseDTO;
import com.upcraft.crm.business.dto.response.BusinessSummaryResponseDTO;
import com.upcraft.crm.common.dto.PageResponseDTO;

/**
 * The businesses (organizations) of the current workspace: list, read, create, edit, deactivate, delete. Every
 * write is checked against the version the editor loaded, writes its audit entry in the same transaction, and
 * never puts personal data in the audit entry.
 */
public interface BusinessService {

    /**
     * Lists businesses, newest first unless a sort is given.
     *
     * @param searchText text matched against name, city, email and code, or null
     * @param active only active (true) or only inactive (false) businesses, or null for both
     * @param page the zero-based page number
     * @param size the page size, 1 to 100
     * @param sortBy name, city or createdAt, or null for createdAt
     * @param sortDirection ASC or DESC, or null for DESC
     * @return the page
     */
    PageResponseDTO<BusinessResponseDTO> listBusinesses(String searchText, Boolean active, int page, int size,
            String sortBy, String sortDirection);

    /**
     * Returns one business.
     *
     * @param businessId the business
     * @return the business
     */
    BusinessResponseDTO getBusiness(UUID businessId);

    /**
     * Returns the counts of one business.
     *
     * @param businessId the business
     * @return the counts
     */
    BusinessSummaryResponseDTO getSummary(UUID businessId);

    /**
     * Creates a business.
     *
     * @param createBusinessRequestDTO the fields
     * @param actorUserId who creates it
     * @param tenantId the workspace
     * @return the new business
     */
    BusinessResponseDTO createBusiness(CreateBusinessRequestDTO createBusinessRequestDTO, UUID actorUserId,
            UUID tenantId);

    /**
     * Changes a business.
     *
     * @param businessId the business
     * @param updateBusinessRequestDTO the fields and the version the editor loaded
     * @param actorUserId who changes it
     * @param tenantId the workspace
     * @return the changed business
     */
    BusinessResponseDTO updateBusiness(UUID businessId, UpdateBusinessRequestDTO updateBusinessRequestDTO,
            UUID actorUserId, UUID tenantId);

    /**
     * Deactivates or reactivates a business. Doing it twice is not an error.
     *
     * @param businessId the business
     * @param active the wanted state
     * @param actorUserId who changes it
     * @param tenantId the workspace
     * @return the business in its new state
     */
    BusinessResponseDTO setActive(UUID businessId, boolean active, UUID actorUserId, UUID tenantId);

    /**
     * Deletes a business (soft delete). Refused while it still has contacts.
     *
     * @param businessId the business
     * @param actorUserId who deletes it
     * @param tenantId the workspace
     */
    void deleteBusiness(UUID businessId, UUID actorUserId, UUID tenantId);
}
