package com.upcraft.crm.contact.service;

import java.util.UUID;

import org.springframework.modulith.NamedInterface;

/**
 * A contact as other modules see it. Holds the name only: other personal data stays in the contact module.
 *
 * @param id the contact id
 * @param fullName the contact's name
 */
@NamedInterface("api")
public record ContactReference(UUID id, String fullName) {
}
