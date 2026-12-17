package com.upcraft.crm.business.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.upcraft.crm.common.validation.HttpUrl;
import com.upcraft.crm.common.validation.PlainText;

/**
 * Body of {@code PATCH /api/v1/businesses/{id}}. It carries every editable field: a field that is left out or
 * empty is cleared, so the editor sends back what it loaded with its changes (the same convention as the role
 * update).
 *
 * @param name the business name (required)
 * @param website a web address starting with http:// or https://
 * @param email the business's general email address
 * @param phonePrimary the main phone number, stored as typed
 * @param phoneSecondary a second phone number, stored as typed
 * @param addressLine street and number
 * @param city the city
 * @param state the state or region
 * @param country the country
 * @param industry the industry or kind of business, free text until the master lists exist
 * @param services what the business does, free text
 * @param code the workspace's own short code for the business
 * @param externalRef the id of the business in another system (for example an ERP)
 * @param version the version the editor loaded; a different current version means someone else changed the
 *         business in between and the change is refused with 409
 */
public record UpdateBusinessRequestDTO(
        @NotBlank(message = "Name is required")
        @Size(max = 200, message = "Name must be at most 200 characters")
        @PlainText
        String name,

        @Size(max = 500, message = "Website must be at most 500 characters")
        @HttpUrl
        String website,

        @Size(max = 254, message = "Email must be at most 254 characters")
        @Email(message = "Email is not valid")
        String email,

        @Size(max = 40, message = "Phone must be at most 40 characters")
        @PlainText
        String phonePrimary,

        @Size(max = 40, message = "Phone must be at most 40 characters")
        @PlainText
        String phoneSecondary,

        @Size(max = 300, message = "Address must be at most 300 characters")
        @PlainText
        String addressLine,

        @Size(max = 100, message = "City must be at most 100 characters")
        @PlainText
        String city,

        @Size(max = 100, message = "State must be at most 100 characters")
        @PlainText
        String state,

        @Size(max = 100, message = "Country must be at most 100 characters")
        @PlainText
        String country,

        @Size(max = 120, message = "Industry must be at most 120 characters")
        @PlainText
        String industry,

        @Size(max = 500, message = "Services must be at most 500 characters")
        @PlainText
        String services,

        @Size(max = 60, message = "Code must be at most 60 characters")
        @PlainText
        String code,

        @Size(max = 120, message = "External reference must be at most 120 characters")
        @PlainText
        String externalRef,

        @NotNull(message = "Version is required")
        Long version) {
}
