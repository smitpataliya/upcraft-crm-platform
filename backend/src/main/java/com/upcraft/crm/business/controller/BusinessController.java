package com.upcraft.crm.business.controller;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.upcraft.crm.business.dto.request.CreateBusinessRequestDTO;
import com.upcraft.crm.business.dto.request.UpdateBusinessRequestDTO;
import com.upcraft.crm.business.dto.response.BusinessResponseDTO;
import com.upcraft.crm.business.dto.response.BusinessSummaryResponseDTO;
import com.upcraft.crm.business.service.BusinessService;
import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.iam.access.AccessLevel;
import com.upcraft.crm.iam.access.PageCode;
import com.upcraft.crm.iam.access.RequiresAccess;
import com.upcraft.crm.iam.security.AuthenticatedUser;
import com.upcraft.crm.iam.security.CurrentUserResolver;

/**
 * HTTP entry point for the businesses (organizations) of the signed-in workspace. Every endpoint needs the
 * BUSINESSES page. Only translates between HTTP and {@link BusinessService}.
 */
@RestController
@RequestMapping("/api/v1/businesses")
@RequiredArgsConstructor
@Tag(name = "Businesses")
public class BusinessController {

    private static final int DEFAULT_PAGE_SIZE = 20;

    private final BusinessService businessService;
    private final CurrentUserResolver currentUserResolver;

    /**
     * Lists businesses.
     *
     * @param q search text, matched against name, city, email and code
     * @param active only active (true) or inactive (false) businesses
     * @param page the zero-based page number
     * @param size the page size, 1 to 100
     * @param sortBy name, city or createdAt
     * @param sortDirection ASC or DESC
     * @return 200 with one page; 400 for an unknown sort field or a page out of range
     */
    @GetMapping
    @RequiresAccess(page = PageCode.BUSINESSES, level = AccessLevel.READ)
    @Operation(summary = "List businesses")
    public ResponseEntity<PageResponseDTO<BusinessResponseDTO>> listBusinesses(
            @RequestParam(required = false) String q, @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "" + DEFAULT_PAGE_SIZE) int size,
            @RequestParam(required = false) String sortBy, @RequestParam(required = false) String sortDirection) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(businessService.listBusinesses(q, active, page, size, sortBy, sortDirection));
    }

    /**
     * Returns one business.
     *
     * @param businessId the business
     * @return 200 with the business; 404 when it does not exist in this workspace
     */
    @GetMapping("/{businessId}")
    @RequiresAccess(page = PageCode.BUSINESSES, level = AccessLevel.READ)
    @Operation(summary = "Get one business")
    public ResponseEntity<BusinessResponseDTO> getBusiness(@PathVariable UUID businessId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(businessService.getBusiness(businessId));
    }

    /**
     * Returns the counts shown on the business card.
     *
     * @param businessId the business
     * @return 200 with the counts; 404 when it does not exist in this workspace
     */
    @GetMapping("/{businessId}/summary")
    @RequiresAccess(page = PageCode.BUSINESSES, level = AccessLevel.READ)
    @Operation(summary = "Get the counts of one business")
    public ResponseEntity<BusinessSummaryResponseDTO> getSummary(@PathVariable UUID businessId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(businessService.getSummary(businessId));
    }

    /**
     * Creates a business.
     *
     * @param createBusinessRequestDTO the fields
     * @return 201 with the new business; 400 for invalid input; 409 when the workspace's limit is reached
     */
    @PostMapping
    @RequiresAccess(page = PageCode.BUSINESSES, level = AccessLevel.WRITE)
    @Operation(summary = "Create a business")
    public ResponseEntity<BusinessResponseDTO> createBusiness(
            @Valid @RequestBody CreateBusinessRequestDTO createBusinessRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        BusinessResponseDTO createdBusiness = businessService.createBusiness(createBusinessRequestDTO,
                actor.userId(), actor.tenantId());
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(createdBusiness);
    }

    /**
     * Changes a business.
     *
     * @param businessId the business
     * @param updateBusinessRequestDTO the fields and the version the editor loaded
     * @return 200 with the changed business; 404 when it does not exist here; 409 for an outdated version
     */
    @PatchMapping("/{businessId}")
    @RequiresAccess(page = PageCode.BUSINESSES, level = AccessLevel.WRITE)
    @Operation(summary = "Change a business")
    public ResponseEntity<BusinessResponseDTO> updateBusiness(@PathVariable UUID businessId,
            @Valid @RequestBody UpdateBusinessRequestDTO updateBusinessRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        BusinessResponseDTO updatedBusiness = businessService.updateBusiness(businessId, updateBusinessRequestDTO,
                actor.userId(), actor.tenantId());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(updatedBusiness);
    }

    /**
     * Deactivates a business. It is kept, but hidden from pickers and closed to new contacts.
     *
     * @param businessId the business
     * @return 200 with the business; 404 when it does not exist here
     */
    @PostMapping("/{businessId}/deactivate")
    @RequiresAccess(page = PageCode.BUSINESSES, level = AccessLevel.WRITE)
    @Operation(summary = "Deactivate a business")
    public ResponseEntity<BusinessResponseDTO> deactivateBusiness(@PathVariable UUID businessId) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(businessService.setActive(businessId, false, actor.userId(), actor.tenantId()));
    }

    /**
     * Reactivates a business.
     *
     * @param businessId the business
     * @return 200 with the business; 404 when it does not exist here
     */
    @PostMapping("/{businessId}/activate")
    @RequiresAccess(page = PageCode.BUSINESSES, level = AccessLevel.WRITE)
    @Operation(summary = "Reactivate a business")
    public ResponseEntity<BusinessResponseDTO> activateBusiness(@PathVariable UUID businessId) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(businessService.setActive(businessId, true, actor.userId(), actor.tenantId()));
    }

    /**
     * Deletes a business that has no contacts.
     *
     * @param businessId the business
     * @return 204; 404 when it does not exist here; 409 while it still has contacts
     */
    @DeleteMapping("/{businessId}")
    @RequiresAccess(page = PageCode.BUSINESSES, level = AccessLevel.WRITE)
    @Operation(summary = "Delete a business without contacts")
    public ResponseEntity<Void> deleteBusiness(@PathVariable UUID businessId) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        businessService.deleteBusiness(businessId, actor.userId(), actor.tenantId());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
