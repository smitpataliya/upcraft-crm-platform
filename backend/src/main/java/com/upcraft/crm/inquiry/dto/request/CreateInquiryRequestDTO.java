package com.upcraft.crm.inquiry.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.upcraft.crm.common.validation.PlainText;

/**
 * Body of {@code POST /api/v1/inquiries}: an inquiry entered by hand. The requester's details, the subject and the
 * message cannot be changed afterwards.
 *
 * @param requesterName who is asking (required)
 * @param requesterEmail the requester's email address (required); stored in lower case
 * @param requesterPhone the requester's phone number, stored as typed
 * @param companyName the company the requester names, free text
 * @param businessId an existing, active business of this workspace the inquiry belongs to, or none
 * @param queryTypeItemId an active item of the inquiry query type list (required)
 * @param subject a short title (required)
 * @param message what the requester wrote (required); line breaks are allowed
 */
public record CreateInquiryRequestDTO(
        @NotBlank(message = "Requester name is required")
        @Size(max = 200, message = "Requester name must be at most 200 characters")
        @PlainText
        String requesterName,

        @NotBlank(message = "Requester email is required")
        @Size(max = 254, message = "Requester email must be at most 254 characters")
        @Email(message = "Requester email is not valid")
        String requesterEmail,

        @Size(max = 40, message = "Phone must be at most 40 characters")
        @PlainText
        String requesterPhone,

        @Size(max = 200, message = "Company name must be at most 200 characters")
        @PlainText
        String companyName,

        UUID businessId,

        @NotNull(message = "Query type is required")
        UUID queryTypeItemId,

        @NotBlank(message = "Subject is required")
        @Size(max = 200, message = "Subject must be at most 200 characters")
        @PlainText
        String subject,

        @NotBlank(message = "Message is required")
        @Size(max = 5000, message = "Message must be at most 5000 characters")
        @PlainText(allowLineBreaks = true)
        String message) {
}
