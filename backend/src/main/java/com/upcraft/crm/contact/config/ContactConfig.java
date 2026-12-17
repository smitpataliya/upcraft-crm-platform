package com.upcraft.crm.contact.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the settings of the contact module.
 */
@Configuration
@EnableConfigurationProperties(CrmContactProperties.class)
public class ContactConfig {
}
