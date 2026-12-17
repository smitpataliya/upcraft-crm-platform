package com.upcraft.crm.contact.dto.response;

import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import com.upcraft.crm.contact.enums.ContactTrait;

/**
 * One contact as the screens show it.
 *
 * @param id the contact id
 * @param businessId the business the contact belongs to
 * @param businessName the name of that business
 * @param fullName the contact's name
 * @param title the contact's role or job title
 * @param email the email address in lower case, or null
 * @param phone the phone number, or null
 * @param linkedinUrl the LinkedIn address, or null
 * @param responsibility what the contact is responsible for
 * @param remarks free notes, or null
 * @param workingHoursStart when the contact starts work, or null
 * @param workingHoursEnd when the contact stops work, or null
 * @param active false when the contact has left or should not be contacted
 * @param emailUnsubscribed true when the contact asked not to receive emails
 * @param traits the personality traits
 * @param createdAt when the contact was created
 * @param updatedAt when the contact was last changed
 * @param version the version to send back when editing
 */
public record ContactResponseDTO(UUID id, UUID businessId, String businessName, String fullName, String title,
        @Schema(nullable = true) String email, @Schema(nullable = true) String phone,
        @Schema(nullable = true) String linkedinUrl, String responsibility, @Schema(nullable = true) String remarks,
        @Schema(nullable = true) LocalTime workingHoursStart, @Schema(nullable = true) LocalTime workingHoursEnd,
        boolean active, boolean emailUnsubscribed, List<ContactTrait> traits, Instant createdAt, Instant updatedAt,
        long version) {
}
