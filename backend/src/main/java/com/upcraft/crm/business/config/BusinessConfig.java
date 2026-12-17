package com.upcraft.crm.business.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the settings of the business module.
 */
@Configuration
@EnableConfigurationProperties(CrmBusinessProperties.class)
public class BusinessConfig {
}
