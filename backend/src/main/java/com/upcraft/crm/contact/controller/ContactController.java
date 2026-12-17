package com.upcraft.crm.contact.controller;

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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.contact.dto.request.CreateContactRequestDTO;
import com.upcraft.crm.contact.dto.request.UpdateContactRequestDTO;
import com.upcraft.crm.contact.dto.response.ContactResponseDTO;
import com.upcraft.crm.contact.service.ContactService;
import com.upcraft.crm.iam.access.AccessLevel;
import com.upcraft.crm.iam.access.PageCode;
import com.upcraft.crm.iam.access.RequiresAccess;
import com.upcraft.crm.iam.security.AuthenticatedUser;
import com.upcraft.crm.iam.security.CurrentUserResolver;

/**
 * HTTP entry point for the contacts of the signed-in workspace. Every endpoint needs the CONTACTS page, including
 * the list of one business's contacts: reading the Businesses page does not allow reading its people. Only
 * translates between HTTP and {@link ContactService}.
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "Contacts")
public class ContactController {

    private static final int DEFAULT_PAGE_SIZE = 20;

    private final ContactService contactService;
    private final CurrentUserResolver currentUserResolver;

    /**
     * Lists contacts.
     *
     * @param q search text, matched against name, email and phone
     * @param businessId only the contacts of this business
     * @param active only active (true) or inactive (false) contacts
     * @param emailUnsubscribed only contacts that did (true) or did not (false) unsubscribe
     * @param page the zero-based page number
     * @param size the page size, 1 to 100
     * @param sortBy fullName, title or createdAt
     * @param sortDirection ASC or DESC
     * @return 200 with one page; 400 for an unknown sort field or a page out of range
     */
    @GetMapping("/api/v1/contacts")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.READ)
    @Operation(summary = "List contacts")
    public ResponseEntity<PageResponseDTO<ContactResponseDTO>> listContacts(@RequestParam(required = false) String q,
            @RequestParam(required = false) UUID businessId, @RequestParam(required = false) Boolean active,
            @RequestParam(required = false) Boolean emailUnsubscribed, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "" + DEFAULT_PAGE_SIZE) int size,
            @RequestParam(required = false) String sortBy, @RequestParam(required = false) String sortDirection) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(contactService.listContacts(q,
                businessId, active, emailUnsubscribed, page, size, sortBy, sortDirection));
    }

    /**
     * Lists the contacts of one business, in name order.
     *
     * @param businessId the business
     * @return 200 with up to 200 contacts; 404 when the business does not exist in this workspace
     */
    @GetMapping("/api/v1/businesses/{businessId}/contacts")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.READ)
    @Operation(summary = "List the contacts of one business")
    public ResponseEntity<List<ContactResponseDTO>> listContactsOfBusiness(@PathVariable UUID businessId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(contactService.listContactsOfBusiness(businessId));
    }

    /**
     * Returns one contact.
     *
     * @param contactId the contact
     * @return 200 with the contact; 404 when it does not exist in this workspace
     */
    @GetMapping("/api/v1/contacts/{contactId}")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.READ)
    @Operation(summary = "Get one contact")
    public ResponseEntity<ContactResponseDTO> getContact(@PathVariable UUID contactId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(contactService.getContact(contactId));
    }

    /**
     * Creates a contact under an active business.
     *
     * @param createContactRequestDTO the fields
     * @return 201 with the new contact; 400 for invalid input; 404 when the business does not exist here; 409 when
     *         the business is inactive or the workspace's limit is reached
     */
    @PostMapping("/api/v1/contacts")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.WRITE)
    @Operation(summary = "Create a contact")
    public ResponseEntity<ContactResponseDTO> createContact(
            @Valid @RequestBody CreateContactRequestDTO createContactRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        ContactResponseDTO createdContact = contactService.createContact(createContactRequestDTO, actor.userId(),
                actor.tenantId());
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore()).body(createdContact);
    }

    /**
     * Changes a contact. The business cannot be changed.
     *
     * @param contactId the contact
     * @param updateContactRequestDTO the fields and the version the editor loaded
     * @return 200 with the changed contact; 404 when it does not exist here; 409 for an outdated version
     */
    @PatchMapping("/api/v1/contacts/{contactId}")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.WRITE)
    @Operation(summary = "Change a contact")
    public ResponseEntity<ContactResponseDTO> updateContact(@PathVariable UUID contactId,
            @Valid @RequestBody UpdateContactRequestDTO updateContactRequestDTO) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        ContactResponseDTO updatedContact = contactService.updateContact(contactId, updateContactRequestDTO,
                actor.userId(), actor.tenantId());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(updatedContact);
    }

    /**
     * Deletes a contact.
     *
     * @param contactId the contact
     * @return 204; 404 when it does not exist here
     */
    @DeleteMapping("/api/v1/contacts/{contactId}")
    @RequiresAccess(page = PageCode.CONTACTS, level = AccessLevel.WRITE)
    @Operation(summary = "Delete a contact")
    public ResponseEntity<Void> deleteContact(@PathVariable UUID contactId) {
        AuthenticatedUser actor = currentUserResolver.requireCurrentUser();
        contactService.deleteContact(contactId, actor.userId(), actor.tenantId());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }
}
