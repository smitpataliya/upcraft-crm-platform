package com.upcraft.crm.engagement.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the settings of the engagement module.
 */
@Configuration
@EnableConfigurationProperties(CrmEngagementProperties.class)
public class EngagementConfig {
}
