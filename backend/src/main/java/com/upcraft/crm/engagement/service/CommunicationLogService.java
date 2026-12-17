package com.upcraft.crm.engagement.service;

import java.util.UUID;

import org.springframework.modulith.NamedInterface;

import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.engagement.dto.request.CreateCommunicationRequestDTO;
import com.upcraft.crm.engagement.dto.request.UpdateCommunicationRequestDTO;
import com.upcraft.crm.engagement.dto.response.CommunicationResponseDTO;

/**
 * Logged conversations on a parent record. The caller (a parent module's controller) has already checked that the
 * member may use the parent's page. Every write runs in one transaction bound to the workspace and writes its history
 * line in the same transaction; a conversation is reached only through the parent it belongs to.
 */
@NamedInterface("api")
public interface CommunicationLogService {

    /**
     * Logs a conversation.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param createCommunicationRequestDTO the fields
     * @param actorUserId the member who logs it
     * @param tenantId the workspace
     * @return the new conversation
     * @throws com.upcraft.crm.common.exception.NotFoundException when the parent or the named follow-up does not
     *         exist here
     * @throws com.upcraft.crm.common.exception.ConflictException when the parent is closed or the limit is reached
     * @throws com.upcraft.crm.common.exception.BadRequestException for a list item or contact that is not usable
     */
    CommunicationResponseDTO logCommunication(String parentType, UUID parentId,
            CreateCommunicationRequestDTO createCommunicationRequestDTO, UUID actorUserId, UUID tenantId);

    /**
     * Lists the conversations of a parent, latest first.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param page the zero-based page number
     * @param size the page size
     * @return the page
     */
    PageResponseDTO<CommunicationResponseDTO> listCommunications(String parentType, UUID parentId, int page,
            int size);

    /**
     * Changes a logged conversation.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param communicationLogId the conversation
     * @param updateCommunicationRequestDTO the fields and the version the editor loaded
     * @param actorUserId the member who changes it
     * @param tenantId the workspace
     * @return the changed conversation
     * @throws com.upcraft.crm.common.exception.ConflictException for an outdated version
     */
    CommunicationResponseDTO updateCommunication(String parentType, UUID parentId, UUID communicationLogId,
            UpdateCommunicationRequestDTO updateCommunicationRequestDTO, UUID actorUserId, UUID tenantId);

    /**
     * Removes a logged conversation (a soft delete; the history keeps the line).
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param communicationLogId the conversation
     * @param actorUserId the member who removes it
     * @param tenantId the workspace
     */
    void removeCommunication(String parentType, UUID parentId, UUID communicationLogId, UUID actorUserId,
            UUID tenantId);
}
