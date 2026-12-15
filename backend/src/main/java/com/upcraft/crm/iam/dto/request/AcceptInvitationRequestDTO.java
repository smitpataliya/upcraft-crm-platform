package com.upcraft.crm.iam.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/auth/accept-invitation}.
 *
 * @param token the token from the invitation link
 * @param password the password the new account will use (12 to 128 characters)
 */
public record AcceptInvitationRequestDTO(
        @NotBlank(message = "Invitation token is required")
        @Size(max = 128, message = "Invitation token is too long")
        String token,

        @NotBlank(message = "Password is required")
        @Size(min = 12, max = 128, message = "Password must be 12 to 128 characters")
        String password) {

    /**
     * Hides the token and the password so they can never reach a log line by accident.
     *
     * @return a text form without the secrets
     */
    @Override
    public String toString() {
        return "AcceptInvitationRequestDTO[token=***, password=***]";
    }
}
