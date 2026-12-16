package com.upcraft.crm.iam.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/members}: who to invite and which role they get.
 *
 * @param email the invitee's email address (stored in lower case)
 * @param fullName the name for a new account; ignored when the email already has an account, whose name is never
 *         changed by an invitation
 * @param roleId the role the member holds once they accept
 */
public record InviteMemberRequestDTO(
        @NotBlank(message = "Email is required")
        @Email(message = "Email is not valid")
        @Size(max = 254, message = "Email must be at most 254 characters")
        String email,

        @NotBlank(message = "Full name is required")
        @Size(max = 150, message = "Full name must be at most 150 characters")
        String fullName,

        @NotNull(message = "Role is required")
        UUID roleId) {
}
