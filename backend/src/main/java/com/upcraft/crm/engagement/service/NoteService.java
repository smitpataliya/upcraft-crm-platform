package com.upcraft.crm.engagement.service;

import java.util.UUID;

import org.springframework.modulith.NamedInterface;

import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.engagement.dto.request.CreateNoteRequestDTO;
import com.upcraft.crm.engagement.dto.response.NoteResponseDTO;

/**
 * Notes on a parent record. The caller (a thin controller of the parent's module) has already checked that the signed-in
 * member may use the parent's page; this service checks the parent itself.
 */
@NamedInterface("api")
public interface NoteService {

    /**
     * Adds a note to a parent and writes the history line in the same transaction.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param createNoteRequestDTO the note text
     * @param actorUserId who writes it
     * @param tenantId the workspace
     * @return the note
     * @throws com.upcraft.crm.common.exception.NotFoundException when the parent does not exist here
     * @throws com.upcraft.crm.common.exception.ConflictException when the parent is closed or has too many notes
     */
    NoteResponseDTO addNote(String parentType, UUID parentId, CreateNoteRequestDTO createNoteRequestDTO,
            UUID actorUserId, UUID tenantId);

    /**
     * Reads one page of the notes of a parent, newest first.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param page the zero-based page
     * @param size the page size, 1 to 100
     * @return the page
     * @throws com.upcraft.crm.common.exception.NotFoundException when the parent does not exist here
     */
    PageResponseDTO<NoteResponseDTO> listNotes(String parentType, UUID parentId, int page, int size);
}
