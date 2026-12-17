package com.upcraft.crm.engagement.service.impl;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.upcraft.crm.contact.service.ContactReference;
import com.upcraft.crm.contact.service.ContactReferenceService;
import com.upcraft.crm.engagement.dto.response.CommunicationResponseDTO;
import com.upcraft.crm.engagement.dto.response.ContactSummaryDTO;
import com.upcraft.crm.engagement.dto.response.FollowUpResponseDTO;
import com.upcraft.crm.engagement.dto.response.MasterItemSummaryDTO;
import com.upcraft.crm.engagement.entity.CommunicationLogContactEntity;
import com.upcraft.crm.engagement.entity.CommunicationLogEntity;
import com.upcraft.crm.engagement.entity.FollowUpContactEntity;
import com.upcraft.crm.engagement.entity.FollowUpEntity;
import com.upcraft.crm.engagement.enums.FollowUpStatus;
import com.upcraft.crm.engagement.repository.CommunicationLogContactRepository;
import com.upcraft.crm.engagement.repository.FollowUpContactRepository;
import com.upcraft.crm.master.service.MasterItemReference;
import com.upcraft.crm.master.service.MasterItemReferenceService;

/**
 * Builds the response DTOs of follow-ups and conversations for a whole page at once: one query for the contact links,
 * one for the contact names and one for the list items, however many rows the page has. Must run inside a transaction
 * of the current workspace.
 */
@Component
public class EngagementResponseAssembler {

    private final FollowUpContactRepository followUpContactRepository;
    private final CommunicationLogContactRepository communicationLogContactRepository;
    private final ContactReferenceService contactReferenceService;
    private final MasterItemReferenceService masterItemReferenceService;
    private final Clock applicationClock;

    /**
     * Creates the assembler.
     *
     * @param followUpContactRepository reads the contacts of follow-ups
     * @param communicationLogContactRepository reads the contacts of conversations
     * @param contactReferenceService gives the names of contacts
     * @param masterItemReferenceService gives the list items
     * @param applicationClock the application clock, which decides what is overdue
     */
    public EngagementResponseAssembler(FollowUpContactRepository followUpContactRepository,
            CommunicationLogContactRepository communicationLogContactRepository,
            ContactReferenceService contactReferenceService, MasterItemReferenceService masterItemReferenceService,
            Clock applicationClock) {
        this.followUpContactRepository = followUpContactRepository;
        this.communicationLogContactRepository = communicationLogContactRepository;
        this.contactReferenceService = contactReferenceService;
        this.masterItemReferenceService = masterItemReferenceService;
        this.applicationClock = applicationClock;
    }

    /**
     * Converts follow-ups, keeping their order.
     *
     * @param followUpEntities the stored follow-ups
     * @return the response DTOs
     */
    public List<FollowUpResponseDTO> toFollowUpResponses(List<FollowUpEntity> followUpEntities) {
        if (followUpEntities.isEmpty()) {
            return List.of();
        }
        Set<UUID> followUpIds = followUpEntities.stream().map(FollowUpEntity::getId).collect(Collectors.toSet());
        Map<UUID, Set<UUID>> contactIdsByFollowUp = followUpContactRepository.findByFollowUpIdIn(followUpIds).stream()
                .collect(Collectors.groupingBy(FollowUpContactEntity::getFollowUpId,
                        Collectors.mapping(FollowUpContactEntity::getContactId, Collectors.toSet())));
        Map<UUID, ContactReference> contactsById = findContacts(contactIdsByFollowUp.values());
        Set<UUID> itemIds = new HashSet<>();
        followUpEntities.forEach(followUpEntity -> {
            itemIds.add(followUpEntity.getModeItemId());
            addIfPresent(itemIds, followUpEntity.getOutcomeItemId());
        });
        Map<UUID, MasterItemReference> itemsById = masterItemReferenceService.findItems(itemIds);
        Instant now = applicationClock.instant();
        return followUpEntities.stream().map(followUpEntity -> buildFollowUp(followUpEntity,
                contactSummaries(contactIdsByFollowUp.get(followUpEntity.getId()), contactsById), itemsById, now))
                .toList();
    }

    /**
     * Converts conversations, keeping their order.
     *
     * @param communicationLogEntities the stored conversations
     * @return the response DTOs
     */
    public List<CommunicationResponseDTO> toCommunicationResponses(
            List<CommunicationLogEntity> communicationLogEntities) {
        if (communicationLogEntities.isEmpty()) {
            return List.of();
        }
        Set<UUID> logIds = communicationLogEntities.stream().map(CommunicationLogEntity::getId)
                .collect(Collectors.toSet());
        Map<UUID, Set<UUID>> contactIdsByLog = communicationLogContactRepository.findByCommunicationLogIdIn(logIds)
                .stream().collect(Collectors.groupingBy(CommunicationLogContactEntity::getCommunicationLogId,
                        Collectors.mapping(CommunicationLogContactEntity::getContactId, Collectors.toSet())));
        Map<UUID, ContactReference> contactsById = findContacts(contactIdsByLog.values());
        Set<UUID> itemIds = new HashSet<>();
        communicationLogEntities.forEach(communicationLogEntity -> {
            itemIds.add(communicationLogEntity.getTypeItemId());
            addIfPresent(itemIds, communicationLogEntity.getOutcomeItemId());
        });
        Map<UUID, MasterItemReference> itemsById = masterItemReferenceService.findItems(itemIds);
        return communicationLogEntities.stream().map(communicationLogEntity -> buildCommunication(
                communicationLogEntity, contactSummaries(contactIdsByLog.get(communicationLogEntity.getId()),
                        contactsById), itemsById)).toList();
    }

    /**
     * Looks up the names of every contact named by any of the given sets.
     */
    private Map<UUID, ContactReference> findContacts(Collection<Set<UUID>> contactIdSets) {
        Set<UUID> contactIds = contactIdSets.stream().flatMap(Set::stream).collect(Collectors.toSet());
        return contactReferenceService.findContacts(contactIds);
    }

    /**
     * Adds an id to a set unless it is null.
     */
    private void addIfPresent(Set<UUID> ids, UUID idOrNull) {
        if (idOrNull != null) {
            ids.add(idOrNull);
        }
    }

    /**
     * Turns contact ids into summaries sorted by name; a contact that was deleted since is left out.
     */
    private List<ContactSummaryDTO> contactSummaries(Set<UUID> contactIds, Map<UUID, ContactReference> contactsById) {
        if (contactIds == null) {
            return List.of();
        }
        return contactIds.stream().map(contactsById::get).filter(Objects::nonNull)
                .map(contact -> new ContactSummaryDTO(contact.id(), contact.fullName()))
                .sorted(Comparator.comparing(ContactSummaryDTO::fullName).thenComparing(ContactSummaryDTO::id))
                .toList();
    }

    /**
     * Builds one follow-up response.
     */
    private FollowUpResponseDTO buildFollowUp(FollowUpEntity followUpEntity, List<ContactSummaryDTO> contacts,
            Map<UUID, MasterItemReference> itemsById, Instant now) {
        boolean overdue = followUpEntity.getFollowUpStatus() == FollowUpStatus.SCHEDULED
                && followUpEntity.getScheduledAt().isBefore(now);
        return new FollowUpResponseDTO(followUpEntity.getId(), followUpEntity.getParentType(),
                followUpEntity.getParentId(), followUpEntity.getSubject(), followUpEntity.getDescription(),
                summaryOf(itemsById, followUpEntity.getModeItemId()), followUpEntity.getScheduledAt(),
                followUpEntity.getFollowUpStatus(), overdue, followUpEntity.getAssigneeUserId(),
                summaryOf(itemsById, followUpEntity.getOutcomeItemId()), followUpEntity.getCompletedAt(),
                followUpEntity.getCompletedByUserId(), followUpEntity.getCompletionNote(),
                followUpEntity.getPreviousFollowUpId(), contacts, followUpEntity.getVersion(),
                followUpEntity.getCreatedAt());
    }

    /**
     * Builds one conversation response.
     */
    private CommunicationResponseDTO buildCommunication(CommunicationLogEntity communicationLogEntity,
            List<ContactSummaryDTO> contacts, Map<UUID, MasterItemReference> itemsById) {
        return new CommunicationResponseDTO(communicationLogEntity.getId(), communicationLogEntity.getParentType(),
                communicationLogEntity.getParentId(), summaryOf(itemsById, communicationLogEntity.getTypeItemId()),
                communicationLogEntity.getDirection(), communicationLogEntity.getSubject(),
                communicationLogEntity.getAgenda(), communicationLogEntity.getStartedAt(),
                communicationLogEntity.getDurationMinutes(),
                summaryOf(itemsById, communicationLogEntity.getOutcomeItemId()), communicationLogEntity.getComment(),
                communicationLogEntity.getLoggedByUserId(), communicationLogEntity.getFollowUpId(), contacts,
                communicationLogEntity.getVersion(), communicationLogEntity.getCreatedAt());
    }

    /**
     * Gives the summary of a list item, or null when the entry has none or the item is gone.
     */
    private MasterItemSummaryDTO summaryOf(Map<UUID, MasterItemReference> itemsById, UUID itemIdOrNull) {
        MasterItemReference masterItemReference = itemIdOrNull == null ? null : itemsById.get(itemIdOrNull);
        if (masterItemReference == null) {
            return null;
        }
        return new MasterItemSummaryDTO(masterItemReference.id(), masterItemReference.code(),
                masterItemReference.label(), masterItemReference.active());
    }
}
