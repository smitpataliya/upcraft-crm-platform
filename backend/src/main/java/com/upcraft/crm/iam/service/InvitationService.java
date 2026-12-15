package com.upcraft.crm.iam.service;

import com.upcraft.crm.iam.dto.request.AcceptInvitationRequestDTO;

/**
 * Lets the holder of an invitation link set the first password of the invited account.
 */
public interface InvitationService {

    /**
     * Accepts an invitation: sets the password, activates the account and the membership, and uses up the
     * invitation. The caller then signs in with the normal login.
     *
     * @param acceptInvitationRequestDTO the token from the link and the chosen password
     * @param clientAddress the address of the caller, used to slow down guessing
     * @throws com.upcraft.crm.common.exception.BadRequestException with the same code for every unusable
     *         token (unknown, used, revoked or expired)
     * @throws com.upcraft.crm.common.exception.TooManyRequestsException when the address is over its limit
     */
    void acceptInvitation(AcceptInvitationRequestDTO acceptInvitationRequestDTO, String clientAddress);
}
