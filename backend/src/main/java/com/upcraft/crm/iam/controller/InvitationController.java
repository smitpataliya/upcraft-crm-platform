package com.upcraft.crm.iam.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.upcraft.crm.iam.access.AnyAuthenticated;
import com.upcraft.crm.iam.access.PublicEndpoint;
import com.upcraft.crm.iam.dto.request.AcceptInvitationRequestDTO;
import com.upcraft.crm.iam.dto.request.AcceptSignedInInvitationRequestDTO;
import com.upcraft.crm.iam.security.AuthenticatedUser;
import com.upcraft.crm.iam.security.CurrentUserResolver;
import com.upcraft.crm.iam.service.InvitationService;

/**
 * HTTP entry point for accepting an invitation. Only translates between HTTP and
 * {@link InvitationService}; it is public (the caller has no account password yet) and never cached.
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication")
public class InvitationController {

    private final InvitationService invitationService;
    private final CurrentUserResolver currentUserResolver;

    /**
     * Sets the first password of an invited account. The caller signs in with the normal login afterwards.
     *
     * @param acceptInvitationRequestDTO the token from the invitation link and the chosen password
     * @param request the request; its remote address is used for throttling (behind a proxy the server
     *         must be configured to resolve the real client address)
     * @return 204 on success; 400 with the same body for every unusable token; 429 when throttled
     */
    @PostMapping("/accept-invitation")
    @PublicEndpoint
    @Operation(summary = "Set the password of an invited account using the invitation token")
    public ResponseEntity<Void> acceptInvitation(
            @Valid @RequestBody AcceptInvitationRequestDTO acceptInvitationRequestDTO, HttpServletRequest request) {
        invitationService.acceptInvitation(acceptInvitationRequestDTO, request.getRemoteAddr());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    /**
     * Accepts an invitation for a person who already has an account. The caller must be signed in as that account;
     * no password is set or changed. Needs no chosen business: the invitation names its own.
     *
     * @param acceptSignedInInvitationRequestDTO the token from the invitation link
     * @param request the request; its remote address is used for throttling
     * @return 204 on success; 400 with the same body for every unusable token, including another account's; 401 when
     *         not signed in; 429 when throttled
     */
    @PostMapping("/accept-invitation/signed-in")
    @AnyAuthenticated
    @Operation(summary = "Accept an invitation as the signed-in account that was invited")
    public ResponseEntity<Void> acceptInvitationSignedIn(
            @Valid @RequestBody AcceptSignedInInvitationRequestDTO acceptSignedInInvitationRequestDTO,
            HttpServletRequest request) {
        AuthenticatedUser signedInUser = currentUserResolver.requireCurrentUser();
        invitationService.acceptInvitationAsSignedInUser(acceptSignedInInvitationRequestDTO, signedInUser.userId(),
                request.getRemoteAddr());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
