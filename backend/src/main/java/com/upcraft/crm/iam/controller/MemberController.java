package com.upcraft.crm.iam.controller;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.upcraft.crm.iam.access.AccessLevel;
import com.upcraft.crm.iam.access.PageCode;
import com.upcraft.crm.iam.access.RequiresAccess;
import com.upcraft.crm.iam.dto.request.InviteMemberRequestDTO;
import com.upcraft.crm.iam.dto.request.UpdateMemberRequestDTO;
import com.upcraft.crm.iam.dto.response.MemberInvitationResponseDTO;
import com.upcraft.crm.iam.dto.response.MemberResponseDTO;
import com.upcraft.crm.iam.security.AuthenticatedUser;
import com.upcraft.crm.iam.security.CurrentUserResolver;
import com.upcraft.crm.iam.service.MemberService;

/**
 * HTTP entry point for the members of a business: list, invite, change role or status, resend and revoke an
 * invitation. Every endpoint needs the admin-only page USERS, so in practice only the Admin role can call it
 * (ADR-0012, ADR-0013). Only translates between HTTP and {@link MemberService}.
 */
@RestController
@RequestMapping("/api/v1/members")
@RequiredArgsConstructor
@Tag(name = "Users")
public class MemberController {

    private final MemberService memberService;
    private final CurrentUserResolver currentUserResolver;

    /**
     * Lists the members of the business.
     *
     * @return 200 with the members, ordered by email
     */
    @GetMapping
    @RequiresAccess(page = PageCode.USERS, level = AccessLevel.READ)
    @Operation(summary = "List the members of the business")
    public ResponseEntity<List<MemberResponseDTO>> listMembers() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(memberService.listMembers());
    }

    /**
     * Invites a person by email with a role. The answer does not reveal whether the email already had an account.
     *
     * @param inviteMemberRequestDTO the email, name and role
     * @return 201 with the new member and whether the email was sent; 404 for an unknown role; 409 when the email is
     *         already a member or a limit is reached; 429 over the daily invitation limit
     */
    @PostMapping
    @RequiresAccess(page = PageCode.USERS, level = AccessLevel.WRITE)
    @Operation(summary = "Invite a member")
    public ResponseEntity<MemberInvitationResponseDTO> inviteMember(
            @Valid @RequestBody InviteMemberRequestDTO inviteMemberRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        MemberInvitationResponseDTO invited = memberService.inviteMember(inviteMemberRequestDTO, actor.userId(),
                actor.tenantId());
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(invited);
    }

    /**
     * Changes a member's role and / or enables or disables them.
     *
     * @param membershipId the member
     * @param updateMemberRequestDTO the change and the version the list showed
     * @return 200 with the member; 404 when unknown in this business; 409 for an outdated version, an impossible
     *         transition or a change that would leave no active Admin
     */
    @PatchMapping("/{membershipId}")
    @RequiresAccess(page = PageCode.USERS, level = AccessLevel.WRITE)
    @Operation(summary = "Change a member's role or status")
    public ResponseEntity<MemberResponseDTO> updateMember(@PathVariable UUID membershipId,
            @Valid @RequestBody UpdateMemberRequestDTO updateMemberRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        MemberResponseDTO updated = memberService.updateMember(membershipId, updateMemberRequestDTO, actor.userId(),
                actor.tenantId());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(updated);
    }

    /**
     * Sends a new invitation to a member who has not joined yet; the old links stop working.
     *
     * @param membershipId the member
     * @return 200 with the member and whether the email was sent; 409 when the member is not waiting to join; 429
     *         when resent too soon or over the daily limit
     */
    @PostMapping("/{membershipId}/resend-invite")
    @RequiresAccess(page = PageCode.USERS, level = AccessLevel.WRITE)
    @Operation(summary = "Resend the invitation of a member who has not joined")
    public ResponseEntity<MemberInvitationResponseDTO> resendInvitation(@PathVariable UUID membershipId) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        MemberInvitationResponseDTO resent = memberService.resendInvitation(membershipId, actor.userId(),
                actor.tenantId());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(resent);
    }

    /**
     * Cancels the open invitation of a member who has not joined yet; the member becomes DISABLED.
     *
     * @param membershipId the member
     * @return 204; 404 when unknown in this business; 409 when the member is not waiting to join
     */
    @DeleteMapping("/{membershipId}/invitation")
    @RequiresAccess(page = PageCode.USERS, level = AccessLevel.WRITE)
    @Operation(summary = "Revoke the invitation of a member who has not joined")
    public ResponseEntity<Void> revokeInvitation(@PathVariable UUID membershipId) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        memberService.revokeInvitation(membershipId, actor.userId(), actor.tenantId());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
