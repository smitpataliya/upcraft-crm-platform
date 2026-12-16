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

import com.upcraft.crm.iam.access.PublicEndpoint;
import com.upcraft.crm.iam.dto.request.AcceptInvitationRequestDTO;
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
}
