package com.upcraft.crm.iam.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.ForbiddenException;
import com.upcraft.crm.iam.access.AnyAuthenticated;
import com.upcraft.crm.iam.dto.response.MeResponseDTO;
import com.upcraft.crm.iam.dto.response.MyAccessResponseDTO;
import com.upcraft.crm.iam.security.AuthenticatedUser;
import com.upcraft.crm.iam.security.CurrentUserResolver;
import com.upcraft.crm.iam.service.AccessService;
import com.upcraft.crm.iam.service.AuthService;

/**
 * Tells the front end who is signed in and which business the token is bound to.
 */
@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
@Tag(name = "Current user")
public class MeController {

    private final AuthService authService;
    private final AccessService accessService;
    private final CurrentUserResolver currentUserResolver;

    /**
     * Returns what the signed-in member may do in the business of the token: the role and the right on every page.
     * The front end builds its menu and buttons from it; the API still refuses what the member may not do.
     *
     * @return 200 with the role and per-page rights; 403 when no business is chosen; never cached
     */
    @GetMapping("/access")
    @AnyAuthenticated
    @Operation(summary = "What may I do in this business")
    public ResponseEntity<MyAccessResponseDTO> getMyAccess() {
        AuthenticatedUser authenticatedUser = currentUserResolver.requireCurrentUser();
        if (authenticatedUser.tenantId() == null) {
            throw new ForbiddenException(ErrorCode.TENANT_NOT_SELECTED, "No business in the access token");
        }
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(accessService.getMyAccess(authenticatedUser.userId(), authenticatedUser.tenantId()));
    }

    /**
     * Returns the signed-in user's profile.
     *
     * @return 200 with the profile; never cached
     */
    @GetMapping
    @AnyAuthenticated
    @Operation(summary = "Who am I")
    public ResponseEntity<MeResponseDTO> getCurrentUser() {
        AuthenticatedUser authenticatedUser = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(authService.getCurrentUser(authenticatedUser.userId(), authenticatedUser.tenantId()));
    }
}
