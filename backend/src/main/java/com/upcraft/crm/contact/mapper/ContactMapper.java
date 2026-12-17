package com.upcraft.crm.contact.mapper;

import java.util.List;

import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import com.upcraft.crm.contact.dto.response.ContactResponseDTO;
import com.upcraft.crm.contact.entity.ContactEntity;
import com.upcraft.crm.contact.enums.ContactTrait;

/**
 * Converts a contact row into its response DTO (MapStruct generates the code).
 */
@Mapper
public interface ContactMapper {

    /**
     * Converts one contact.
     *
     * @param contactEntity the stored contact
     * @param businessName the name of the contact's business
     * @return the response DTO
     */
    @Mapping(source = "contactEntity.id", target = "id")
    @Mapping(source = "contactEntity.businessId", target = "businessId")
    @Mapping(source = "businessName", target = "businessName")
    ContactResponseDTO toResponse(ContactEntity contactEntity, String businessName);

    /**
     * Converts the stored trait names into traits.
     *
     * @param storedTraits the names in the database column
     * @return the traits, in the stored order
     */
    default List<ContactTrait> toTraits(List<String> storedTraits) {
        return storedTraits == null ? List.of() : storedTraits.stream().map(ContactTrait::valueOf).toList();
    }
}
