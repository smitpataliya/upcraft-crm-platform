package com.upcraft.crm.iam.dto.response;

import java.time.Instant;
import java.util.UUID;

import com.upcraft.crm.iam.enums.MembershipStatus;

/**
 * One member of the business as the Users screen shows it.
 *
 * @param id the membership id (used in the member endpoints)
 * @param email the member's email
 * @param fullName the member's name; null until the person has joined
 * @param roleId the member's role
 * @param roleName the role's name
 * @param status INVITED, ACTIVE or DISABLED
 * @param invitationExpiresAt when the open invitation stops working; null when none is open
 * @param lastLoginAt when the member last signed in to this business; null if never
 * @param version the version to send back when changing the member
 */
public record MemberResponseDTO(UUID id, String email, String fullName, UUID roleId, String roleName,
        MembershipStatus status, Instant invitationExpiresAt, Instant lastLoginAt, long version) {
}
