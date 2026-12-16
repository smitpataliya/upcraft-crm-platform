package com.upcraft.crm.business.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;

/**
 * Limits of the CRM businesses (organizations) of one workspace. They stop runaway creation before the import step
 * exists; raise them by setting {@code crm.business.max-businesses-per-tenant}.
 *
 * @param maxBusinessesPerTenant most businesses (active or not, not deleted) one workspace may hold
 */
@Validated
@ConfigurationProperties(prefix = "crm.business")
public record CrmBusinessProperties(@Min(1) @DefaultValue("5000") int maxBusinessesPerTenant) {
}
