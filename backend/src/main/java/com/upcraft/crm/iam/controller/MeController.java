package com.upcraft.crm.iam.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.upcraft.crm.iam.dto.response.MeResponseDTO;
import com.upcraft.crm.iam.security.AuthenticatedUser;
import com.upcraft.crm.iam.security.CurrentUserResolver;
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
    private final CurrentUserResolver currentUserResolver;

    /**
     * Returns the signed-in user's profile.
     *
     * @return 200 with the profile; never cached
     */
    @GetMapping
    @Operation(summary = "Who am I")
    public ResponseEntity<MeResponseDTO> getCurrentUser() {
        AuthenticatedUser authenticatedUser = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(authService.getCurrentUser(authenticatedUser.userId(), authenticatedUser.tenantId()));
    }
}
