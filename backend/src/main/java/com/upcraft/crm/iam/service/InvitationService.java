package com.upcraft.crm.iam.service;

import java.util.UUID;

import com.upcraft.crm.iam.dto.request.AcceptInvitationRequestDTO;
import com.upcraft.crm.iam.dto.request.AcceptSignedInInvitationRequestDTO;

/**
 * Lets the holder of an invitation link join: a new person sets the first password of the invited account, a person who
 * already has an account signs in and accepts.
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

    /**
     * Accepts an invitation for an account that already exists: the caller is signed in and the token must belong to
     * that very account. Activates the membership and uses up the invitation; no password is touched.
     *
     * @param acceptSignedInInvitationRequestDTO the token from the link
     * @param signedInUserId the account of the signed-in caller
     * @param clientAddress the address of the caller, used to slow down guessing
     * @throws com.upcraft.crm.common.exception.BadRequestException with the same code for every unusable token,
     *         including a token that belongs to another account
     * @throws com.upcraft.crm.common.exception.TooManyRequestsException when the address is over its limit
     */
    void acceptInvitationAsSignedInUser(AcceptSignedInInvitationRequestDTO acceptSignedInInvitationRequestDTO,
            UUID signedInUserId, String clientAddress);
}
