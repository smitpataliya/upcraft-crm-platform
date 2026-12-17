package com.upcraft.crm.engagement.mapper;

import org.mapstruct.Mapper;

import com.upcraft.crm.engagement.dto.response.AssignmentResponseDTO;
import com.upcraft.crm.engagement.dto.response.NoteResponseDTO;
import com.upcraft.crm.engagement.dto.response.TimelineEventResponseDTO;
import com.upcraft.crm.engagement.entity.AssignmentEntity;
import com.upcraft.crm.engagement.entity.HistoryEventEntity;
import com.upcraft.crm.engagement.entity.NoteEntity;

/**
 * Converts notes, assignments and history events into their response DTOs (MapStruct generates the code).
 */
@Mapper
public interface EngagementMapper {

    /**
     * Converts one note.
     *
     * @param noteEntity the stored note
     * @return the response DTO
     */
    NoteResponseDTO toNoteResponse(NoteEntity noteEntity);

    /**
     * Converts one assignment.
     *
     * @param assignmentEntity the stored assignment
     * @return the response DTO
     */
    AssignmentResponseDTO toAssignmentResponse(AssignmentEntity assignmentEntity);

    /**
     * Converts one history event.
     *
     * @param historyEventEntity the stored event
     * @return the response DTO
     */
    TimelineEventResponseDTO toTimelineEventResponse(HistoryEventEntity historyEventEntity);
}
