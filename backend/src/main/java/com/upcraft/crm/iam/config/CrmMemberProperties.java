package com.upcraft.crm.iam.config;

import java.time.Duration;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Limits and links of member management (ADR-0013). The limits keep the member list unpaged and stop an Admin from
 * using the invitation email as a relay.
 *
 * @param maxMembersPerBusiness most memberships (any status) one business may have
 * @param maxInvitationsPerBusinessPerDay most invitations one business may create in 24 hours (invites and resends)
 * @param resendCooldown shortest time between two invitations for the same member
 * @param joinUrl address of the page where a person who already has an account signs in and accepts, from
 *         {@code CRM_INVITATION_JOIN_URL}; the token is appended after a {@code #}. Empty is allowed: the
 *         invitation is then created but no email can be built, and the response says it was not sent
 */
@Validated
@ConfigurationProperties(prefix = "crm.members")
public record CrmMemberProperties(
        @Min(2) @DefaultValue("200") int maxMembersPerBusiness,
        @Min(1) @DefaultValue("50") int maxInvitationsPerBusinessPerDay,
        @NotNull @DefaultValue("60s") Duration resendCooldown,
        @NotNull @DefaultValue("") String joinUrl) {
}
