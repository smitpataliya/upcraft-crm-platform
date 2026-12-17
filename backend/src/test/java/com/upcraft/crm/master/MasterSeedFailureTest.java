package com.upcraft.crm.master;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.upcraft.crm.iam.model.ProvisionBusinessRequest;
import com.upcraft.crm.iam.service.ProvisioningService;
import com.upcraft.crm.master.service.MasterSeedService;
import com.upcraft.crm.master.support.AbstractMasterIntegrationTest;

/**
 * MD-1, the failure half: when seeding the lists fails, provisioning is rolled back and no half-created business is
 * left. In its own class because the spy gives it its own application context.
 */
class MasterSeedFailureTest extends AbstractMasterIntegrationTest {

    @Autowired
    private ProvisioningService provisioningService;

    @MockitoSpyBean
    private MasterSeedService masterSeedService;

    // MD-1: a failing seed rolls the whole provisioning back (no business, no buyer account).
    @Test
    void seedFailure_rollsBack() {
        String businessSlug = "md-" + UUID.randomUUID().toString().substring(0, 12);
        String buyerEmail = uniqueEmail();
        doThrow(new IllegalStateException("seed failed on purpose")).when(masterSeedService)
                .seedMissingItems(any());

        assertThatThrownBy(() -> provisioningService.provisionBusiness(
                new ProvisionBusinessRequest("Rolled Back Ltd", businessSlug, "Seed Buyer", buyerEmail)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("seed failed on purpose");

        assertThat(readSuperuserString("select count(*)::text from tenant where slug = ?", businessSlug))
                .isEqualTo("0");
        assertThat(readSuperuserString("select count(*)::text from app_user where email = ?", buyerEmail))
                .isEqualTo("0");
    }
}
