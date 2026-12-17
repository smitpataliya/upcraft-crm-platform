package com.upcraft.crm.iam.model;

import java.util.UUID;

import org.springframework.modulith.NamedInterface;

/**
 * Published inside the provisioning transaction, after the business and its Admin exist, so that another module can
 * add what every new business needs (for example its master lists) in the same transaction. A listener that fails
 * stops the provisioning and nothing is kept. The event carries only the id of the new business.
 *
 * @param tenantId the new business; the current transaction is already bound to it
 */
@NamedInterface("api")
public record BusinessProvisionedEvent(UUID tenantId) {
}
