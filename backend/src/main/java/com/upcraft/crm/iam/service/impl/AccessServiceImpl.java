package com.upcraft.crm.iam.service.impl;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.ForbiddenException;
import com.upcraft.crm.iam.access.CallerAccess;
import com.upcraft.crm.iam.access.CallerAccessProvider;
import com.upcraft.crm.iam.access.PageCode;
import com.upcraft.crm.iam.access.PagePermission;
import com.upcraft.crm.iam.dto.response.AccessPageResponseDTO;
import com.upcraft.crm.iam.dto.response.MyAccessResponseDTO;
import com.upcraft.crm.iam.service.AccessService;

/**
 * Builds the "what may I do" answer from the same source the access check uses, so the menu the front end shows
 * can never promise more than the API will allow.
 */
@Service
@RequiredArgsConstructor
public class AccessServiceImpl implements AccessService {

    private final CallerAccessProvider callerAccessProvider;

    /**
     * {@inheritDoc}
     */
    @Override
    public MyAccessResponseDTO getMyAccess(UUID userId, UUID tenantId) {
        CallerAccess callerAccess = callerAccessProvider.provide(userId, tenantId).orElseThrow(
                () -> new ForbiddenException(ErrorCode.ACCESS_DENIED,
                        "No active membership with a live role. userId=" + userId + ", tenantId=" + tenantId));
        Map<String, MyAccessResponseDTO.Permission> permissionsByPage = new LinkedHashMap<>();
        for (PageCode pageCode : PageCode.values()) {
            PagePermission pagePermission = callerAccess.permissionFor(pageCode);
            permissionsByPage.put(pageCode.name(),
                    new MyAccessResponseDTO.Permission(pagePermission.canRead(), pagePermission.canWrite()));
        }
        return new MyAccessResponseDTO(new MyAccessResponseDTO.RoleReference(callerAccess.roleId(),
                callerAccess.roleName(), callerAccess.systemRole()), permissionsByPage);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<AccessPageResponseDTO> listPages() {
        return Arrays.stream(PageCode.values())
                .map(pageCode -> new AccessPageResponseDTO(pageCode.name(), pageCode.getPageGroup().name(),
                        pageCode.getDisplayName(), pageCode.getDescription(), pageCode.isAdminOnly()))
                .toList();
    }
}
