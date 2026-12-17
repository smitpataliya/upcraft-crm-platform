package com.upcraft.crm.iam.service;

import java.util.List;
import java.util.UUID;

import org.springframework.modulith.NamedInterface;

/**
 * Lists the businesses of the platform for work that has to visit every one of them (a start-up task that adds missing
 * default data, later the outbox and scheduled jobs). It returns ids only; what to do inside a business is done under
 * that business's own binding.
 */
@NamedInterface("api")
public interface TenantDirectory {

    /**
     * Lists the businesses that are active and not suspended, in a stable order.
     *
     * @return the business ids; empty when there are none
     */
    List<UUID> findActiveBusinessIds();
}
