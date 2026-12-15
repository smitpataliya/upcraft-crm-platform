package com.upcraft.crm.iam.config;

import java.time.Duration;

import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Settings of the invitation link the buyer of a new business receives.
 *
 * @param acceptUrl address of the page where the buyer sets a password, from {@code CRM_INVITATION_ACCEPT_URL};
 *         the token is appended after a {@code #} so it never reaches a server log. Empty is allowed so the
 *         web application starts without it; the provisioning command refuses to run while it is empty or
 *         when it is not https (plain http only for localhost)
 * @param validity how long an invitation can be used; between one hour and 30 days, otherwise the
 *         application does not start. A lost or expired link is replaced with the re-invite command
 */
@Validated
@ConfigurationProperties(prefix = "crm.invitation")
public record CrmInvitationProperties(
        @NotNull @DefaultValue("") String acceptUrl,
        @NotNull @DefaultValue("3d") Duration validity) {

    private static final Duration MINIMUM_VALIDITY = Duration.ofHours(1);
    private static final Duration MAXIMUM_VALIDITY = Duration.ofDays(30);

    /**
     * Refuses a validity that would make links born expired or live for too long.
     */
    public CrmInvitationProperties {
        if (validity.compareTo(MINIMUM_VALIDITY) < 0 || validity.compareTo(MAXIMUM_VALIDITY) > 0) {
            throw new IllegalArgumentException("crm.invitation.validity must be between " + MINIMUM_VALIDITY
                    + " and " + MAXIMUM_VALIDITY);
        }
    }
}
