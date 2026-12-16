package com.upcraft.crm.iam.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Registers the settings of the provisioning step (invitation link and the command's inputs).
 */
@Configuration
@EnableConfigurationProperties({CrmInvitationProperties.class, ProvisioningProperties.class,
        CrmMemberProperties.class})
public class ProvisioningConfig {
}
