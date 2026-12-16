package com.upcraft.crm.notification.mail;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Used while {@code crm.mail.enabled} is false (the default): sends nothing and says so. The invitation still exists,
 * so an Admin can resend once mail is configured. It logs neither the link nor the address.
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "crm.mail", name = "enabled", havingValue = "false", matchIfMissing = true)
public class DisabledInvitationEmailSender implements InvitationEmailSender {

    /**
     * {@inheritDoc}
     */
    @Override
    public boolean send(InvitationEmail invitationEmail) {
        log.warn("Invitation email not sent: crm.mail.enabled is false");
        return false;
    }
}
