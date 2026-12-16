package com.upcraft.crm.iam.dto.response;

/**
 * Answer to inviting a member or resending an invitation. The shape is the same whether or not the email already had
 * an account.
 *
 * @param member the member after the change
 * @param invitationEmailSent true when the email was handed to the mail server; false when mail is switched off, the
 *         link address is not configured, or sending failed (the Admin can resend)
 */
public record MemberInvitationResponseDTO(MemberResponseDTO member, boolean invitationEmailSent) {
}
