package com.upcraft.crm.iam.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of {@code POST /api/v1/auth/login}.
 *
 * @param email the account email
 * @param password the account password
 */
public record LoginRequestDTO(
        @NotBlank(message = "Email is required")
        @Email(message = "Email is not valid")
        @Size(max = 320, message = "Email is too long")
        String email,

        @NotBlank(message = "Password is required")
        @Size(max = 128, message = "Password is too long")
        String password) {

    /**
     * Hides the password so it can never reach a log line by accident.
     *
     * @return a text form without the password
     */
    @Override
    public String toString() {
        return "LoginRequestDTO[email=" + email + ", password=***]";
    }
}
