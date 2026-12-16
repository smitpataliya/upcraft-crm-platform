package com.upcraft.crm.iam.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.upcraft.crm.iam.access.AccessLevel;
import com.upcraft.crm.iam.access.PageCode;
import com.upcraft.crm.iam.access.RequiresAccess;
import com.upcraft.crm.iam.dto.response.AccessPageResponseDTO;
import com.upcraft.crm.iam.service.AccessService;

/**
 * Lists the pages of the access matrix, for the rows of the role editor.
 */
@RestController
@RequestMapping("/api/v1/pages")
@RequiredArgsConstructor
@Tag(name = "Roles and access")
public class AccessPageController {

    private final AccessService accessService;

    /**
     * Lists every page of the registry in menu order.
     *
     * @return 200 with the pages
     */
    @GetMapping
    @RequiresAccess(page = PageCode.ROLES_AND_ACCESS, level = AccessLevel.READ)
    @Operation(summary = "List the pages a role can be given access to")
    public ResponseEntity<List<AccessPageResponseDTO>> listPages() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(accessService.listPages());
    }
}
