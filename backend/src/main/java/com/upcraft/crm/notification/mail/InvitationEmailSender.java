package com.upcraft.crm.notification.mail;

/**
 * Delivers an invitation email. The member service depends only on this interface, so the provider (SMTP today)
 * can change without touching it (ADR-0013).
 */
public interface InvitationEmailSender {

    /**
     * Sends one invitation email. Implementations never log the link or the address.
     *
     * @param invitationEmail the email to send
     * @return true when the email was handed to the mail server; false when sending is switched off
     * @throws RuntimeException when the mail server refuses or cannot be reached
     */
    boolean send(InvitationEmail invitationEmail);
}
