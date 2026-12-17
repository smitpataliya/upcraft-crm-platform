package com.upcraft.crm.iam.service.impl;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.upcraft.crm.iam.repository.PlatformProvisioningRepository;
import com.upcraft.crm.iam.service.TenantDirectory;

/**
 * Reads the list of active businesses from the global business table, which the runtime role may read.
 */
@Service
public class TenantDirectoryImpl implements TenantDirectory {

    private final PlatformProvisioningRepository platformProvisioningRepository;
    private final TransactionTemplate readOnlyTransactionTemplate;

    /**
     * Creates the service.
     *
     * @param platformProvisioningRepository reads the global business table
     * @param platformTransactionManager the tenant-aware transaction manager
     */
    public TenantDirectoryImpl(PlatformProvisioningRepository platformProvisioningRepository,
            PlatformTransactionManager platformTransactionManager) {
        this.platformProvisioningRepository = platformProvisioningRepository;
        this.readOnlyTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.readOnlyTransactionTemplate.setReadOnly(true);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<UUID> findActiveBusinessIds() {
        return readOnlyTransactionTemplate.execute(
                transactionStatus -> platformProvisioningRepository.findActiveBusinessIds());
    }
}
