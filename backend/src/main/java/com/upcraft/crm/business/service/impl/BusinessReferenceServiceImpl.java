package com.upcraft.crm.business.service.impl;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.upcraft.crm.business.entity.BusinessEntity;
import com.upcraft.crm.business.repository.BusinessRepository;
import com.upcraft.crm.business.service.BusinessReferenceService;
import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.common.exception.NotFoundException;

/**
 * Answers other modules' questions about businesses. Runs inside the caller's transaction, which is bound to the
 * workspace, so the tenant filter and Row-Level Security apply.
 */
@Service
public class BusinessReferenceServiceImpl implements BusinessReferenceService {

    private final BusinessRepository businessRepository;

    /**
     * Creates the service.
     *
     * @param businessRepository reads businesses
     */
    public BusinessReferenceServiceImpl(BusinessRepository businessRepository) {
        this.businessRepository = businessRepository;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public BusinessReference requireActiveBusiness(UUID businessId) {
        // A shared row lock until the caller's transaction ends: the business cannot be deleted while the caller adds
        // a contact to it.
        BusinessEntity businessEntity = businessRepository.findByIdSharedLock(businessId)
                .orElseThrow(() -> new NotFoundException(
                        ErrorCode.RESOURCE_NOT_FOUND, "No such business. businessId=" + businessId));
        if (!businessEntity.isActive()) {
            throw new ConflictException(ErrorCode.BUSINESS_INACTIVE, "Business is inactive. businessId=" + businessId);
        }
        return new BusinessReference(businessEntity.getId(), businessEntity.getName());
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public Map<UUID, String> findNames(Collection<UUID> businessIds) {
        Map<UUID, String> namesById = new HashMap<>();
        if (businessIds.isEmpty()) {
            return namesById;
        }
        businessRepository.findAllById(businessIds)
                .forEach(businessEntity -> namesById.put(businessEntity.getId(), businessEntity.getName()));
        return namesById;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean exists(UUID businessId) {
        return businessRepository.existsById(businessId);
    }
}
