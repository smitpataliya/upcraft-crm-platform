package com.upcraft.crm.notification.mail;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the mail settings of the application.
 */
@Configuration
@EnableConfigurationProperties(CrmMailProperties.class)
public class MailConfig {
}
