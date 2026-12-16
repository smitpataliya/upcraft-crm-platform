package com.upcraft.crm.iam.service;

import java.util.List;
import java.util.UUID;

import com.upcraft.crm.iam.dto.request.InviteMemberRequestDTO;
import com.upcraft.crm.iam.dto.request.UpdateMemberRequestDTO;
import com.upcraft.crm.iam.dto.response.MemberInvitationResponseDTO;
import com.upcraft.crm.iam.dto.response.MemberResponseDTO;

/**
 * Manages the members of the current business: invite, change role, disable and enable, resend and revoke an
 * invitation (doc 10, ADR-0013). Every write runs in one transaction bound to the business, is audited in that
 * transaction, and keeps the business's last active Admin.
 */
public interface MemberService {

    /**
     * Lists the members of the business.
     *
     * @return the members, ordered by email
     */
    List<MemberResponseDTO> listMembers();

    /**
     * Invites a person by email. The person may be new or already have an account; the answer is the same.
     *
     * @param inviteMemberRequestDTO the email, name and role
     * @param actorUserId the Admin who invites
     * @param tenantId the business
     * @return the new member and whether the email was sent
     * @throws com.upcraft.crm.common.exception.ConflictException when the email already belongs to a member or a limit
     *         is reached
     * @throws com.upcraft.crm.common.exception.NotFoundException when the role does not exist in the business
     */
    MemberInvitationResponseDTO inviteMember(InviteMemberRequestDTO inviteMemberRequestDTO, UUID actorUserId,
            UUID tenantId);

    /**
     * Changes a member's role and / or enables or disables them.
     *
     * @param membershipId the member
     * @param updateMemberRequestDTO the change and the version the caller saw
     * @param actorUserId the Admin who changes
     * @param tenantId the business
     * @return the member after the change
     * @throws com.upcraft.crm.common.exception.ConflictException for an outdated version, an impossible transition
     *         or a change that would leave the business without an active Admin
     */
    MemberResponseDTO updateMember(UUID membershipId, UpdateMemberRequestDTO updateMemberRequestDTO,
            UUID actorUserId, UUID tenantId);

    /**
     * Sends a new invitation to a member who has not joined yet; the old links stop working.
     *
     * @param membershipId the member
     * @param actorUserId the Admin who resends
     * @param tenantId the business
     * @return the member and whether the email was sent
     * @throws com.upcraft.crm.common.exception.TooManyRequestsException when resent too soon or over the daily limit
     */
    MemberInvitationResponseDTO resendInvitation(UUID membershipId, UUID actorUserId, UUID tenantId);

    /**
     * Cancels the open invitation of a member who has not joined yet; the member becomes DISABLED.
     *
     * @param membershipId the member
     * @param actorUserId the Admin who revokes
     * @param tenantId the business
     */
    void revokeInvitation(UUID membershipId, UUID actorUserId, UUID tenantId);
}
