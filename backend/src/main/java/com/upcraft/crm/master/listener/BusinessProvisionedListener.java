package com.upcraft.crm.master.listener;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.upcraft.crm.iam.model.BusinessProvisionedEvent;
import com.upcraft.crm.master.service.MasterSeedService;

/**
 * Gives a new business its system list items inside the provisioning transaction. The listener is synchronous on
 * purpose: if seeding fails, provisioning rolls back and no half-set-up business exists.
 */
@Component
public class BusinessProvisionedListener {

    private final MasterSeedService masterSeedService;

    /**
     * Creates the listener.
     *
     * @param masterSeedService adds the missing items
     */
    public BusinessProvisionedListener(MasterSeedService masterSeedService) {
        this.masterSeedService = masterSeedService;
    }

    /**
     * Seeds the new business.
     *
     * @param businessProvisionedEvent the event carrying the new business id
     */
    @EventListener
    public void onBusinessProvisioned(BusinessProvisionedEvent businessProvisionedEvent) {
        masterSeedService.seedMissingItems(businessProvisionedEvent.tenantId());
    }
}
