package com.upcraft.crm.iam.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/auth/accept-invitation/signed-in}: the token from the link an existing account
 * received. The caller must be signed in as the invited account.
 *
 * @param token the token from the invitation link
 */
public record AcceptSignedInInvitationRequestDTO(
        @NotBlank(message = "Invitation token is required")
        @Size(max = 128, message = "Invitation token is too long")
        String token) {

    /**
     * Hides the token so it can never reach a log line by accident.
     *
     * @return a text form without the secret
     */
    @Override
    public String toString() {
        return "AcceptSignedInInvitationRequestDTO[token=***]";
    }
}
