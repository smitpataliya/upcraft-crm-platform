package com.upcraft.crm.master.service.impl;

import java.util.List;
import java.util.UUID;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.upcraft.crm.common.persistence.TenantAdvisoryLockRepository;
import com.upcraft.crm.iam.service.TenantDirectory;
import com.upcraft.crm.master.service.MasterBackfillService;
import com.upcraft.crm.master.service.MasterSeedService;
import com.upcraft.crm.platform.tenancy.TenantTaskRunner;

/**
 * Seeds each active workspace in its own transaction bound to that workspace. An advisory lock makes two instances that
 * start at the same time take turns, so the second finds nothing left to add.
 */
@Slf4j
@Service
public class MasterBackfillServiceImpl implements MasterBackfillService {

    private static final String SEED_LOCK_PURPOSE = "crm.master.seed";

    private final TenantDirectory tenantDirectory;
    private final TenantTaskRunner tenantTaskRunner;
    private final MasterSeedService masterSeedService;
    private final TenantAdvisoryLockRepository tenantAdvisoryLockRepository;
    private final TransactionTemplate writeTransactionTemplate;

    /**
     * Creates the service.
     *
     * @param tenantDirectory lists the active workspaces
     * @param tenantTaskRunner binds one workspace to the thread for the length of its seeding
     * @param masterSeedService adds the missing items
     * @param tenantAdvisoryLockRepository makes concurrent seeding of one workspace take turns
     * @param platformTransactionManager the tenant-aware transaction manager
     */
    public MasterBackfillServiceImpl(TenantDirectory tenantDirectory, TenantTaskRunner tenantTaskRunner,
            MasterSeedService masterSeedService, TenantAdvisoryLockRepository tenantAdvisoryLockRepository,
            PlatformTransactionManager platformTransactionManager) {
        this.tenantDirectory = tenantDirectory;
        this.tenantTaskRunner = tenantTaskRunner;
        this.masterSeedService = masterSeedService;
        this.tenantAdvisoryLockRepository = tenantAdvisoryLockRepository;
        this.writeTransactionTemplate = new TransactionTemplate(platformTransactionManager);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public int backfillAllBusinesses() {
        List<UUID> businessIds = tenantDirectory.findActiveBusinessIds();
        int failedBusinesses = 0;
        int seededItems = 0;
        for (UUID tenantId : businessIds) {
            try {
                seededItems += tenantTaskRunner.callAs(tenantId, () -> seedOneBusiness(tenantId));
            } catch (RuntimeException seedFailure) {
                failedBusinesses++;
                log.error("Master list seeding failed; the business keeps what it has. tenantId={}", tenantId,
                        seedFailure);
            }
        }
        log.info("Master list backfill finished. businesses={}, itemsAdded={}, failed={}", businessIds.size(),
                seededItems, failedBusinesses);
        return failedBusinesses;
    }

    /**
     * Seeds one workspace inside its own write transaction, after taking the seed lock.
     */
    private int seedOneBusiness(UUID tenantId) {
        return writeTransactionTemplate.execute(transactionStatus -> {
            tenantAdvisoryLockRepository.acquireUntilTransactionEnds(SEED_LOCK_PURPOSE, tenantId);
            return masterSeedService.seedMissingItems(tenantId);
        });
    }
}
