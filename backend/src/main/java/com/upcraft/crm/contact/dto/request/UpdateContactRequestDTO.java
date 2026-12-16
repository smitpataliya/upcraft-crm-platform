package com.upcraft.crm.contact.dto.request;

import java.time.LocalTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.upcraft.crm.common.validation.HttpUrl;
import com.upcraft.crm.common.validation.PlainText;
import com.upcraft.crm.contact.enums.ContactTrait;

/**
 * Body of {@code PATCH /api/v1/contacts/{id}}. It carries every editable field: an optional field that is left out
 * or empty is cleared, so the editor sends back what it loaded with its changes. The business cannot be changed.
 *
 * @param fullName the contact's name (required)
 * @param title the contact's role or job title (required)
 * @param email the email address; stored in lower case
 * @param phone the phone number, stored as typed
 * @param linkedinUrl a web address starting with http:// or https://
 * @param responsibility what the contact is responsible for (required)
 * @param remarks free notes about the contact
 * @param workingHoursStart when the contact starts work (HH:mm); give both working hours or neither
 * @param workingHoursEnd when the contact stops work (HH:mm), after the start
 * @param active false when the contact has left or should not be contacted (required)
 * @param emailUnsubscribed true when the contact asked not to receive emails (required)
 * @param traits the personality traits, from the fixed list of eight; empty or left out for none
 * @param version the version the editor loaded; a different current version means someone else changed the
 *         contact in between and the change is refused with 409
 */
public record UpdateContactRequestDTO(
        @NotBlank(message = "Name is required")
        @Size(max = 200, message = "Name must be at most 200 characters")
        @PlainText
        String fullName,

        @NotBlank(message = "Role is required")
        @Size(max = 120, message = "Role must be at most 120 characters")
        @PlainText
        String title,

        @Size(max = 254, message = "Email must be at most 254 characters")
        @Email(message = "Email is not valid")
        String email,

        @Size(max = 40, message = "Phone must be at most 40 characters")
        @PlainText
        String phone,

        @Size(max = 500, message = "LinkedIn address must be at most 500 characters")
        @HttpUrl
        String linkedinUrl,

        @NotBlank(message = "Responsibility is required")
        @Size(max = 500, message = "Responsibility must be at most 500 characters")
        @PlainText
        String responsibility,

        @Size(max = 2000, message = "Remarks must be at most 2000 characters")
        @PlainText(allowLineBreaks = true)
        String remarks,

        LocalTime workingHoursStart,

        LocalTime workingHoursEnd,

        @NotNull(message = "Active is required")
        Boolean active,

        @NotNull(message = "Email unsubscribed is required")
        Boolean emailUnsubscribed,

        @Size(max = 8, message = "At most 8 traits")
        List<ContactTrait> traits,

        @NotNull(message = "Version is required")
        Long version) {

    /**
     * Checks that the working hours are both given or both left out, and that the start is before the end.
     *
     * @return true when the working hours are consistent
     */
    @JsonIgnore
    @Schema(hidden = true)
    @AssertTrue(message = "Give both working hours, the start before the end, or neither")
    public boolean isWorkingHoursConsistent() {
        return WorkingHours.isConsistent(workingHoursStart, workingHoursEnd);
    }
}
