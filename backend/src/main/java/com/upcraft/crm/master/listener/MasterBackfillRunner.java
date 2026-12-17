package com.upcraft.crm.master.listener;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import com.upcraft.crm.master.config.CrmMasterProperties;
import com.upcraft.crm.master.service.MasterBackfillService;

/**
 * Runs the backfill once when the application starts, so workspaces that existed before a list was added get its
 * system items. Not run by the provisioning command, which only creates one workspace (and seeds it itself).
 */
@Component
@Profile("!provision")
public class MasterBackfillRunner implements ApplicationRunner {

    private final MasterBackfillService masterBackfillService;
    private final CrmMasterProperties crmMasterProperties;

    /**
     * Creates the runner.
     *
     * @param masterBackfillService seeds the existing workspaces
     * @param crmMasterProperties tells whether the start-up backfill is switched on
     */
    public MasterBackfillRunner(MasterBackfillService masterBackfillService, CrmMasterProperties crmMasterProperties) {
        this.masterBackfillService = masterBackfillService;
        this.crmMasterProperties = crmMasterProperties;
    }

    /**
     * Seeds every existing workspace unless the start-up backfill is switched off.
     *
     * @param applicationArguments the start-up arguments (unused)
     */
    @Override
    public void run(ApplicationArguments applicationArguments) {
        if (crmMasterProperties.backfillOnStartup()) {
            masterBackfillService.backfillAllBusinesses();
        }
    }
}
