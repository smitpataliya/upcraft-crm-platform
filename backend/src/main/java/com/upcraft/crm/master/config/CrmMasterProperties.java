package com.upcraft.crm.master.config;

import jakarta.validation.constraints.Min;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Settings of the master lists.
 *
 * @param maxItemsPerType most items (active or not, not deleted) one list of one workspace may hold; lists are
 *         returned whole, so this also bounds the size of a response
 * @param backfillOnStartup whether the application adds missing system items to existing workspaces when it starts
 */
@Validated
@ConfigurationProperties(prefix = "crm.master")
public record CrmMasterProperties(@Min(1) @DefaultValue("200") int maxItemsPerType,
        @DefaultValue("true") boolean backfillOnStartup) {
}
