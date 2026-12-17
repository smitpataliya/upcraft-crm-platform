package com.upcraft.crm.engagement.service;

import java.util.UUID;

import org.springframework.modulith.NamedInterface;

import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.engagement.dto.request.CancelFollowUpRequestDTO;
import com.upcraft.crm.engagement.dto.request.CompleteFollowUpRequestDTO;
import com.upcraft.crm.engagement.dto.request.CreateFollowUpRequestDTO;
import com.upcraft.crm.engagement.dto.request.RescheduleFollowUpRequestDTO;
import com.upcraft.crm.engagement.dto.request.UpdateFollowUpRequestDTO;
import com.upcraft.crm.engagement.dto.response.FollowUpResponseDTO;

/**
 * Follow-ups on a parent record. The caller (a parent module's controller) has already checked that the member may use
 * the parent's page. Every write runs in one transaction bound to the workspace and writes its history line in the
 * same transaction; a follow-up is reached only through the parent it belongs to.
 */
@NamedInterface("api")
public interface FollowUpService {

    /**
     * Schedules a follow-up.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param createFollowUpRequestDTO the fields
     * @param actorUserId the member who schedules it
     * @param tenantId the workspace
     * @return the new follow-up
     * @throws com.upcraft.crm.common.exception.NotFoundException when the parent does not exist here
     * @throws com.upcraft.crm.common.exception.ConflictException when the parent is closed or the limit is reached
     * @throws com.upcraft.crm.common.exception.BadRequestException for a list item, contact or person that is not
     *         usable
     */
    FollowUpResponseDTO createFollowUp(String parentType, UUID parentId,
            CreateFollowUpRequestDTO createFollowUpRequestDTO, UUID actorUserId, UUID tenantId);

    /**
     * Lists the follow-ups of a parent, latest due date first.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param page the zero-based page number
     * @param size the page size
     * @return the page
     */
    PageResponseDTO<FollowUpResponseDTO> listFollowUps(String parentType, UUID parentId, int page, int size);

    /**
     * Changes an open follow-up (not its date).
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param followUpId the follow-up
     * @param updateFollowUpRequestDTO the fields and the version the editor loaded
     * @param actorUserId the member who changes it
     * @param tenantId the workspace
     * @return the changed follow-up
     * @throws com.upcraft.crm.common.exception.ConflictException for an outdated version or a follow-up that is not
     *         open
     */
    FollowUpResponseDTO updateFollowUp(String parentType, UUID parentId, UUID followUpId,
            UpdateFollowUpRequestDTO updateFollowUpRequestDTO, UUID actorUserId, UUID tenantId);

    /**
     * Completes an open follow-up with an outcome.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param followUpId the follow-up
     * @param completeFollowUpRequestDTO the outcome and the version the editor loaded
     * @param actorUserId the member who completes it
     * @param tenantId the workspace
     * @return the completed follow-up
     * @throws com.upcraft.crm.common.exception.ConflictException for an outdated version or a follow-up that is not
     *         open
     */
    FollowUpResponseDTO completeFollowUp(String parentType, UUID parentId, UUID followUpId,
            CompleteFollowUpRequestDTO completeFollowUpRequestDTO, UUID actorUserId, UUID tenantId);

    /**
     * Moves an open follow-up to another date: the old one becomes RESCHEDULED and a new one is scheduled.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param followUpId the follow-up
     * @param rescheduleFollowUpRequestDTO the new date and the version the editor loaded
     * @param actorUserId the member who reschedules it
     * @param tenantId the workspace
     * @return the new follow-up
     * @throws com.upcraft.crm.common.exception.ConflictException for an outdated version or a follow-up that is not
     *         open
     */
    FollowUpResponseDTO rescheduleFollowUp(String parentType, UUID parentId, UUID followUpId,
            RescheduleFollowUpRequestDTO rescheduleFollowUpRequestDTO, UUID actorUserId, UUID tenantId);

    /**
     * Cancels an open follow-up.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param followUpId the follow-up
     * @param cancelFollowUpRequestDTO the version the editor loaded
     * @param actorUserId the member who cancels it
     * @param tenantId the workspace
     * @return the cancelled follow-up
     * @throws com.upcraft.crm.common.exception.ConflictException for an outdated version or a follow-up that is not
     *         open
     */
    FollowUpResponseDTO cancelFollowUp(String parentType, UUID parentId, UUID followUpId,
            CancelFollowUpRequestDTO cancelFollowUpRequestDTO, UUID actorUserId, UUID tenantId);
}
