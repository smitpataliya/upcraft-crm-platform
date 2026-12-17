package com.upcraft.crm.master;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.context.annotation.Profile;

import com.upcraft.crm.master.config.CrmMasterProperties;
import com.upcraft.crm.master.listener.MasterBackfillRunner;
import com.upcraft.crm.master.service.MasterBackfillService;

/**
 * Unit tests for {@link MasterBackfillRunner} (GP-2): verifies start-up property gating and the {@code !provision}
 * profile exclusion without starting the full database context.
 */
class MasterBackfillRunnerTest {

    private static final int DEFAULT_MAX_ITEMS_PER_TYPE = 200;
    private static final String EXCLUDED_PROVISION_PROFILE = "!provision";

    /**
     * GP2-1: when {@code crm.master.backfill-on-startup} is true, the runner invokes
     * {@link MasterBackfillService#backfillAllBusinesses()} once.
     */
    @Test
    void run_whenBackfillOnStartupTrue_callsBackfillAllBusinessesOnce() {
        MasterBackfillService masterBackfillService = mock(MasterBackfillService.class);
        CrmMasterProperties crmMasterProperties = new CrmMasterProperties(DEFAULT_MAX_ITEMS_PER_TYPE, true);
        MasterBackfillRunner masterBackfillRunner = new MasterBackfillRunner(masterBackfillService,
                crmMasterProperties);
        ApplicationArguments applicationArguments = new DefaultApplicationArguments();

        masterBackfillRunner.run(applicationArguments);

        verify(masterBackfillService, times(1)).backfillAllBusinesses();
        verifyNoMoreInteractions(masterBackfillService);
    }

    /**
     * GP2-2: when {@code crm.master.backfill-on-startup} is false, the runner does not invoke the backfill service.
     */
    @Test
    void run_whenBackfillOnStartupFalse_neverCallsBackfillService() {
        MasterBackfillService masterBackfillService = mock(MasterBackfillService.class);
        CrmMasterProperties crmMasterProperties = new CrmMasterProperties(DEFAULT_MAX_ITEMS_PER_TYPE, false);
        MasterBackfillRunner masterBackfillRunner = new MasterBackfillRunner(masterBackfillService,
                crmMasterProperties);
        ApplicationArguments applicationArguments = new DefaultApplicationArguments();

        masterBackfillRunner.run(applicationArguments);

        verifyNoInteractions(masterBackfillService);
    }

    /**
     * GP2-3: {@link MasterBackfillRunner} must carry {@code @Profile("!provision")} so the one-off provisioning
     * command does not trigger a full backfill.
     */
    @Test
    void classAnnotations_includeExcludedProvisionProfile() {
        Profile profileAnnotation = MasterBackfillRunner.class.getAnnotation(Profile.class);

        assertThat(profileAnnotation).isNotNull();
        assertThat(profileAnnotation.value()).containsExactly(EXCLUDED_PROVISION_PROFILE);
    }
}
