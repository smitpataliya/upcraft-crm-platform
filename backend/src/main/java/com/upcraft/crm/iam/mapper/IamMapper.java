package com.upcraft.crm.iam.mapper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.upcraft.crm.iam.dto.response.MeResponseDTO;
import com.upcraft.crm.iam.dto.response.TenantSummaryResponseDTO;
import com.upcraft.crm.iam.entity.AppUserEntity;
import com.upcraft.crm.iam.repository.ActiveMembershipProjection;

/**
 * Converts login-related database rows into response DTOs (MapStruct generates the code).
 */
@Mapper
public interface IamMapper {

    /**
     * Converts one membership row into a business summary.
     *
     * @param activeMembershipProjection the row from find_active_memberships
     * @return the summary DTO
     */
    @Mapping(source = "tenantId", target = "id")
    @Mapping(source = "tenantName", target = "name")
    TenantSummaryResponseDTO toTenantSummary(ActiveMembershipProjection activeMembershipProjection);

    /**
     * Converts a list of membership rows into business summaries.
     *
     * @param activeMembershipProjections the rows from find_active_memberships
     * @return the summaries in the same order
     */
    List<TenantSummaryResponseDTO> toTenantSummaries(List<ActiveMembershipProjection> activeMembershipProjections);

    /**
     * Builds the "who am I" response from the account and the chosen business.
     *
     * @param appUserEntity the signed-in account
     * @param tenantSummaryResponseDTO the chosen business, or null
     * @return the response DTO
     */
    @Mapping(source = "appUserEntity.id", target = "userId")
    @Mapping(source = "appUserEntity.email", target = "email")
    @Mapping(source = "appUserEntity.fullName", target = "fullName")
    @Mapping(source = "tenantSummaryResponseDTO", target = "tenant")
    MeResponseDTO toMeResponse(AppUserEntity appUserEntity, TenantSummaryResponseDTO tenantSummaryResponseDTO);
}
