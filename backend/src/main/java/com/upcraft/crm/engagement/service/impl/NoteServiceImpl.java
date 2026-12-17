package com.upcraft.crm.engagement.service.impl;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.common.util.ListQuerySupport;
import com.upcraft.crm.common.util.TextCleaner;
import com.upcraft.crm.engagement.config.CrmEngagementProperties;
import com.upcraft.crm.engagement.dto.request.CreateNoteRequestDTO;
import com.upcraft.crm.engagement.dto.response.NoteResponseDTO;
import com.upcraft.crm.engagement.entity.NoteEntity;
import com.upcraft.crm.engagement.enums.EngagementEventType;
import com.upcraft.crm.engagement.mapper.EngagementMapper;
import com.upcraft.crm.engagement.repository.NoteRepository;
import com.upcraft.crm.engagement.service.HistoryRecorder;
import com.upcraft.crm.engagement.service.NoteService;

/**
 * Notes on a parent record. A write runs in one transaction bound to the workspace: it locks the parent, checks that the
 * parent is open and the limit is not reached, stores the note and writes the history line. The history line says that a
 * note was added and never repeats the text.
 */
@Service
public class NoteServiceImpl implements NoteService {

    private static final String SORT_CREATED_AT = "createdAt";
    private static final String NOTE_ADDED_SUMMARY = "Note added";

    private final NoteRepository noteRepository;
    private final EngagementParentResolver engagementParentResolver;
    private final HistoryRecorder historyRecorder;
    private final EngagementMapper engagementMapper;
    private final CrmEngagementProperties crmEngagementProperties;
    private final TransactionTemplate readOnlyTransactionTemplate;
    private final TransactionTemplate writeTransactionTemplate;

    /**
     * Creates the service.
     *
     * @param noteRepository reads and writes notes
     * @param engagementParentResolver checks the parent
     * @param historyRecorder writes the history line
     * @param engagementMapper converts rows to response DTOs
     * @param crmEngagementProperties holds the limit of notes per parent
     * @param platformTransactionManager the tenant-aware transaction manager
     */
    public NoteServiceImpl(NoteRepository noteRepository, EngagementParentResolver engagementParentResolver,
            HistoryRecorder historyRecorder, EngagementMapper engagementMapper,
            CrmEngagementProperties crmEngagementProperties, PlatformTransactionManager platformTransactionManager) {
        this.noteRepository = noteRepository;
        this.engagementParentResolver = engagementParentResolver;
        this.historyRecorder = historyRecorder;
        this.engagementMapper = engagementMapper;
        this.crmEngagementProperties = crmEngagementProperties;
        this.readOnlyTransactionTemplate = new TransactionTemplate(platformTransactionManager);
        this.readOnlyTransactionTemplate.setReadOnly(true);
        this.writeTransactionTemplate = new TransactionTemplate(platformTransactionManager);
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public NoteResponseDTO addNote(String parentType, UUID parentId, CreateNoteRequestDTO createNoteRequestDTO,
            UUID actorUserId, UUID tenantId) {
        return writeTransactionTemplate.execute(transactionStatus -> {
            engagementParentResolver.requireOpenParentForWrite(parentType, parentId, tenantId);
            if (noteRepository.countByParentTypeAndParentId(parentType, parentId)
                    >= crmEngagementProperties.maxNotesPerParent()) {
                throw new ConflictException(ErrorCode.ENGAGEMENT_LIMIT_REACHED,
                        "Note limit reached. parentType=" + parentType + ", parentId=" + parentId);
            }
            NoteEntity noteEntity = new NoteEntity();
            noteEntity.setParentType(parentType);
            noteEntity.setParentId(parentId);
            noteEntity.setBody(TextCleaner.required(createNoteRequestDTO.body()));
            NoteEntity savedNote = noteRepository.saveAndFlush(noteEntity);
            historyRecorder.record(parentType, parentId, EngagementEventType.NOTE_ADDED.name(), NOTE_ADDED_SUMMARY,
                    savedNote.getId(), actorUserId);
            return engagementMapper.toNoteResponse(savedNote);
        });
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public PageResponseDTO<NoteResponseDTO> listNotes(String parentType, UUID parentId, int page, int size) {
        Pageable pageable = ListQuerySupport.buildPageable(page, size, null, null,
                Map.of(SORT_CREATED_AT, SORT_CREATED_AT), SORT_CREATED_AT, Sort.Direction.DESC);
        Pageable stablePageable = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(),
                pageable.getSort().and(Sort.by(Sort.Direction.DESC, "id")));
        return readOnlyTransactionTemplate.execute(transactionStatus -> {
            engagementParentResolver.requireParent(parentType, parentId);
            Page<NoteEntity> foundPage = noteRepository.findByParentTypeAndParentId(parentType, parentId,
                    stablePageable);
            List<NoteResponseDTO> noteResponses = foundPage.getContent().stream()
                    .map(engagementMapper::toNoteResponse).toList();
            return PageResponseDTO.of(foundPage, noteResponses);
        });
    }
}
