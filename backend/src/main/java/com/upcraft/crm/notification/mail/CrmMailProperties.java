package com.upcraft.crm.notification.mail;

import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Settings of outgoing email (ADR-0013). The SMTP connection itself (host, port, user, password) is Spring's own
 * {@code spring.mail.*}, read from the environment; no secret is kept here.
 *
 * @param enabled true to send invitation emails through SMTP; false (the default) to create invitations without
 *         sending, so the application starts with no mail configuration
 * @param fromAddress the sender address of every email, from {@code CRM_MAIL_FROM}; required when mail is enabled
 */
@Validated
@ConfigurationProperties(prefix = "crm.mail")
public record CrmMailProperties(
        @DefaultValue("false") boolean enabled,
        @NotNull @DefaultValue("") String fromAddress) {
}
