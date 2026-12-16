package com.upcraft.crm.iam.support;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import com.upcraft.crm.notification.mail.InvitationEmail;
import com.upcraft.crm.notification.mail.InvitationEmailSender;

/**
 * TEST ONLY (lives in src/test, never packaged). Replaces the real sender in every integration test: remembers each
 * email so a test can read the invitation link, and can be told to fail the next send.
 */
@Primary
@Component
public class RecordingInvitationEmailSender implements InvitationEmailSender {

    private static final String TOKEN_SEPARATOR = "#";

    private final List<InvitationEmail> sentEmails = new CopyOnWriteArrayList<>();
    private final AtomicBoolean failNextSend = new AtomicBoolean(false);

    /**
     * Records the email, then fails when a test asked for one failure.
     *
     * @param invitationEmail the email
     * @return always true
     */
    @Override
    public boolean send(InvitationEmail invitationEmail) {
        sentEmails.add(invitationEmail);
        if (failNextSend.getAndSet(false)) {
            throw new IllegalStateException("simulated mail server failure");
        }
        return true;
    }

    /**
     * Makes the next send throw, once.
     */
    public void failNextSend() {
        failNextSend.set(true);
    }

    /**
     * Returns every email sent to an address, oldest first.
     *
     * @param toAddress the address
     * @return the emails
     */
    public List<InvitationEmail> emailsTo(String toAddress) {
        return sentEmails.stream().filter(email -> email.toAddress().equalsIgnoreCase(toAddress)).toList();
    }

    /**
     * Returns the newest email sent to an address.
     *
     * @param toAddress the address
     * @return the email
     * @throws IllegalStateException when nothing was sent to the address
     */
    public InvitationEmail latestTo(String toAddress) {
        List<InvitationEmail> emails = emailsTo(toAddress);
        if (emails.isEmpty()) {
            throw new IllegalStateException("No email was sent to the address");
        }
        return emails.get(emails.size() - 1);
    }

    /**
     * Returns the token in the link of an email (the text after the {@code #}).
     *
     * @param invitationEmail the email
     * @return the token
     */
    public static String tokenOf(InvitationEmail invitationEmail) {
        return invitationEmail.link().substring(invitationEmail.link().indexOf(TOKEN_SEPARATOR) + 1);
    }
}
