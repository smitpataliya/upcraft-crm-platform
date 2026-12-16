package com.upcraft.crm.iam.service;

import java.util.List;
import java.util.UUID;

import com.upcraft.crm.iam.dto.response.AccessPageResponseDTO;
import com.upcraft.crm.iam.dto.response.MyAccessResponseDTO;

/**
 * Tells the front end what the signed-in member may do (doc 10 section 5) and which pages exist.
 */
public interface AccessService {

    /**
     * Returns the member's role and the right on every page of the business the request is bound to.
     *
     * @param userId the signed-in account
     * @param tenantId the business of the access token
     * @return the role and the per-page rights
     * @throws com.upcraft.crm.common.exception.ForbiddenException when the account has no active membership
     */
    MyAccessResponseDTO getMyAccess(UUID userId, UUID tenantId);

    /**
     * Lists every page of the registry, in menu order, for the rows of the matrix editor.
     *
     * @return the pages
     */
    List<AccessPageResponseDTO> listPages();
}
