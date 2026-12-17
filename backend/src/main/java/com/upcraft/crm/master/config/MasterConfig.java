package com.upcraft.crm.master.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the settings of the master module.
 */
@Configuration
@EnableConfigurationProperties(CrmMasterProperties.class)
public class MasterConfig {
}
