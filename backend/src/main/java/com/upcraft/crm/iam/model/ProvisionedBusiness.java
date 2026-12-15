package com.upcraft.crm.iam.model;

import java.time.Instant;
import java.util.UUID;

/**
 * Result of provisioning. Holds the only copy of the invitation token: it is not stored anywhere (only its
 * hash is), so the caller must hand it to the buyer and then drop it.
 *
 * @param tenantId id of the new business
 * @param userId id of the buyer's account
 * @param membershipId id of the buyer's membership
 * @param invitationToken the secret token for the invitation link
 * @param invitationExpiresAt when the invitation stops working
 */
public record ProvisionedBusiness(UUID tenantId, UUID userId, UUID membershipId, String invitationToken,
        Instant invitationExpiresAt) {

    /**
     * Hides the token so it can never reach a log line by accident.
     *
     * @return a text form without the token
     */
    @Override
    public String toString() {
        return "ProvisionedBusiness[tenantId=" + tenantId + ", userId=" + userId + ", membershipId=" + membershipId
                + ", invitationToken=***, invitationExpiresAt=" + invitationExpiresAt + "]";
    }
}
