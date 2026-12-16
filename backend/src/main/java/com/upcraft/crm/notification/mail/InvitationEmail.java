package com.upcraft.crm.notification.mail;

import java.time.Instant;

import org.springframework.modulith.NamedInterface;

/**
 * Everything one invitation email needs. The link holds the secret token, so this record hides it from its text
 * form and must never be logged.
 *
 * @param toAddress the invitee's email address
 * @param businessName the business that invites
 * @param link the full link the invitee opens (address of the page plus the token after a {@code #})
 * @param expiresAt when the link stops working
 * @param existingAccount true when the invitee already has an account and signs in to accept; false when they
 *         set a first password
 */
@NamedInterface("api")
public record InvitationEmail(String toAddress, String businessName, String link, Instant expiresAt,
        boolean existingAccount) {

    /**
     * Hides the link and the address so a log line can never leak them.
     *
     * @return a text form without the secrets
     */
    @Override
    public String toString() {
        return "InvitationEmail[existingAccount=" + existingAccount + ", expiresAt=" + expiresAt + "]";
    }
}
