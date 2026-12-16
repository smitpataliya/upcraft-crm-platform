package com.upcraft.crm.notification.mail;

import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Sends the invitation as a plain-text email through Spring's {@link JavaMailSender} (SMTP settings come from
 * {@code spring.mail.*}). Active only when {@code crm.mail.enabled} is true; then the sender address and the SMTP host
 * must be configured or the application does not start. A failure is thrown to the caller, which tells the Admin
 * "not sent"; nothing here logs the link or the address.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "crm.mail", name = "enabled", havingValue = "true")
public class SmtpInvitationEmailSender implements InvitationEmailSender {

    private static final Pattern CONTROL_CHARACTERS = Pattern.compile("\\p{Cntrl}+");
    private static final DateTimeFormatter EXPIRY_FORMAT =
            DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm 'UTC'").withZone(ZoneOffset.UTC);

    private final JavaMailSender javaMailSender;
    private final CrmMailProperties crmMailProperties;

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean send(InvitationEmail invitationEmail) {
        String businessName = CONTROL_CHARACTERS.matcher(invitationEmail.businessName()).replaceAll(" ").trim();
        SimpleMailMessage mailMessage = new SimpleMailMessage();
        mailMessage.setFrom(crmMailProperties.fromAddress());
        mailMessage.setTo(invitationEmail.toAddress());
        mailMessage.setSubject("You have been invited to " + businessName);
        mailMessage.setText(buildBody(invitationEmail, businessName));
        javaMailSender.send(mailMessage);
        return true;
    }

    /**
     * Builds the text: who invites, what to do, the link, and when it stops working.
     */
    private String buildBody(InvitationEmail invitationEmail, String businessName) {
        String instruction = invitationEmail.existingAccount()
                ? "Sign in with your existing account and accept the invitation:"
                : "Open this link to choose your password and join:";
        return "You have been invited to join " + businessName + ".\n\n"
                + instruction + "\n" + invitationEmail.link() + "\n\n"
                + "The link works once and stops working on " + EXPIRY_FORMAT.format(invitationEmail.expiresAt())
                + ".\nIf you did not expect this invitation, you can ignore this email.\n";
    }
}
