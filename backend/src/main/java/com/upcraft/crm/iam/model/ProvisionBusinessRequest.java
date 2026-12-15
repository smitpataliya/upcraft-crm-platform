package com.upcraft.crm.iam.model;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Input of {@code ProvisioningService}: the business to create and the buyer who becomes its Admin.
 *
 * @param businessName display name of the business
 * @param businessSlug optional address name (lower case letters, digits, single hyphens inside); null means
 *         it is made from the business name
 * @param buyerFullName display name of the buyer
 * @param buyerEmail email of the buyer
 */
public record ProvisionBusinessRequest(
        @NotBlank(message = "Business name is required")
        @Size(max = 200, message = "Business name is too long")
        String businessName,

        @Size(max = 63, message = "Business address is too long")
        @Pattern(regexp = "^[a-z0-9]([a-z0-9-]*[a-z0-9])?$",
                message = "Business address may contain only lower case letters, digits and hyphens")
        String businessSlug,

        @NotBlank(message = "Buyer name is required")
        @Size(max = 200, message = "Buyer name is too long")
        String buyerFullName,

        @NotBlank(message = "Buyer email is required")
        @Email(message = "Buyer email is not valid")
        @Size(max = 320, message = "Buyer email is too long")
        String buyerEmail) {

    /**
     * Hides the buyer's personal data so it can never reach a log line by accident.
     *
     * @return a text form without the buyer's name and email
     */
    @Override
    public String toString() {
        return "ProvisionBusinessRequest[businessName=" + businessName + ", businessSlug=" + businessSlug + "]";
    }
}
