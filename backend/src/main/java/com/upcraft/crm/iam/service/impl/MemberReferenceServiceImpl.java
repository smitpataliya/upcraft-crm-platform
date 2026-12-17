package com.upcraft.crm.iam.service.impl;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.upcraft.crm.iam.enums.MembershipStatus;
import com.upcraft.crm.iam.repository.TenantMembershipRepository;
import com.upcraft.crm.iam.service.MemberReferenceService;

/**
 * Answers other modules' questions about members. Runs inside the caller's transaction, which is bound to the
 * workspace, so the tenant filter and Row-Level Security apply.
 */
@Service
public class MemberReferenceServiceImpl implements MemberReferenceService {

    private final TenantMembershipRepository tenantMembershipRepository;

    /**
     * Creates the service.
     *
     * @param tenantMembershipRepository reads memberships
     */
    public MemberReferenceServiceImpl(TenantMembershipRepository tenantMembershipRepository) {
        this.tenantMembershipRepository = tenantMembershipRepository;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean isActiveMember(UUID userId) {
        return tenantMembershipRepository.findRoleIdOfActiveMember(userId, MembershipStatus.ACTIVE).isPresent();
    }
}
