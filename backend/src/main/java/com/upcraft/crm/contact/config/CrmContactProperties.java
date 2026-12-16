package com.upcraft.crm.contact.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Min;

/**
 * Limits of the contacts of one workspace. They stop runaway creation before the import step exists; raise them by
 * setting {@code crm.contact.max-contacts-per-tenant}.
 *
 * @param maxContactsPerTenant most contacts (active or not, not deleted) one workspace may hold
 */
@Validated
@ConfigurationProperties(prefix = "crm.contact")
public record CrmContactProperties(@Min(1) @DefaultValue("20000") int maxContactsPerTenant) {
}
