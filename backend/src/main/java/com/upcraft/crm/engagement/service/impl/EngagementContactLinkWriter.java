package com.upcraft.crm.engagement.service.impl;

import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.upcraft.crm.common.enums.RecordStatus;
import com.upcraft.crm.engagement.entity.CommunicationLogContactEntity;
import com.upcraft.crm.engagement.entity.FollowUpContactEntity;
import com.upcraft.crm.engagement.repository.CommunicationLogContactRepository;
import com.upcraft.crm.engagement.repository.FollowUpContactRepository;

/**
 * Keeps the contacts of a follow-up or a conversation equal to the set a request names: adds the new ones (after they
 * are checked) and soft-deletes the ones that were taken off. Must run inside a write transaction of the current
 * workspace.
 */
@Component
public class EngagementContactLinkWriter {

    private final FollowUpContactRepository followUpContactRepository;
    private final CommunicationLogContactRepository communicationLogContactRepository;
    private final EngagementReferenceChecker engagementReferenceChecker;
    private final Clock applicationClock;

    /**
     * Creates the writer.
     *
     * @param followUpContactRepository stores the contacts of follow-ups
     * @param communicationLogContactRepository stores the contacts of conversations
     * @param engagementReferenceChecker checks that a contact exists here
     * @param applicationClock the application clock
     */
    public EngagementContactLinkWriter(FollowUpContactRepository followUpContactRepository,
            CommunicationLogContactRepository communicationLogContactRepository,
            EngagementReferenceChecker engagementReferenceChecker, Clock applicationClock) {
        this.followUpContactRepository = followUpContactRepository;
        this.communicationLogContactRepository = communicationLogContactRepository;
        this.engagementReferenceChecker = engagementReferenceChecker;
        this.applicationClock = applicationClock;
    }

    /**
     * Makes the contacts of a follow-up equal to the wanted set.
     *
     * @param followUpId the follow-up
     * @param wantedContactIds the contacts it must have afterwards (null means none)
     * @param actorUserId the member who makes the change
     */
    public void syncFollowUpContacts(UUID followUpId, Set<UUID> wantedContactIds, UUID actorUserId) {
        Set<UUID> wanted = wantedContactIds == null ? Set.of() : wantedContactIds;
        List<FollowUpContactEntity> existingLinks = followUpContactRepository.findByFollowUpId(followUpId);
        Set<UUID> existingContactIds = existingLinks.stream().map(FollowUpContactEntity::getContactId)
                .collect(Collectors.toSet());
        Set<UUID> addedContactIds = new HashSet<>(wanted);
        addedContactIds.removeAll(existingContactIds);
        engagementReferenceChecker.requireContacts(addedContactIds);
        existingLinks.stream().filter(link -> !wanted.contains(link.getContactId()))
                .forEach(link -> markRemoved(link, actorUserId));
        addedContactIds.forEach(contactId -> followUpContactRepository.save(newFollowUpLink(followUpId, contactId)));
        followUpContactRepository.flush();
    }

    /**
     * Makes the contacts of a conversation equal to the wanted set.
     *
     * @param communicationLogId the conversation
     * @param wantedContactIds the contacts it must have afterwards (null means none)
     * @param actorUserId the member who makes the change
     */
    public void syncCommunicationContacts(UUID communicationLogId, Set<UUID> wantedContactIds, UUID actorUserId) {
        Set<UUID> wanted = wantedContactIds == null ? Set.of() : wantedContactIds;
        List<CommunicationLogContactEntity> existingLinks = communicationLogContactRepository
                .findByCommunicationLogId(communicationLogId);
        Set<UUID> existingContactIds = existingLinks.stream().map(CommunicationLogContactEntity::getContactId)
                .collect(Collectors.toSet());
        Set<UUID> addedContactIds = new HashSet<>(wanted);
        addedContactIds.removeAll(existingContactIds);
        engagementReferenceChecker.requireContacts(addedContactIds);
        existingLinks.stream().filter(link -> !wanted.contains(link.getContactId()))
                .forEach(link -> markRemoved(link, actorUserId));
        addedContactIds.forEach(contactId -> communicationLogContactRepository
                .save(newCommunicationLink(communicationLogId, contactId)));
        communicationLogContactRepository.flush();
    }

    /**
     * Copies the contacts of one follow-up to another (a rescheduled follow-up keeps its contacts). The contacts were
     * checked when they were first added.
     *
     * @param fromFollowUpId the follow-up that is replaced
     * @param toFollowUpId the follow-up that replaces it
     */
    public void copyFollowUpContacts(UUID fromFollowUpId, UUID toFollowUpId) {
        followUpContactRepository.findByFollowUpId(fromFollowUpId).forEach(link -> followUpContactRepository
                .save(newFollowUpLink(toFollowUpId, link.getContactId())));
        followUpContactRepository.flush();
    }

    /**
     * Builds a new link between a follow-up and a contact.
     */
    private FollowUpContactEntity newFollowUpLink(UUID followUpId, UUID contactId) {
        FollowUpContactEntity followUpContactEntity = new FollowUpContactEntity();
        followUpContactEntity.setFollowUpId(followUpId);
        followUpContactEntity.setContactId(contactId);
        return followUpContactEntity;
    }

    /**
     * Builds a new link between a conversation and a contact.
     */
    private CommunicationLogContactEntity newCommunicationLink(UUID communicationLogId, UUID contactId) {
        CommunicationLogContactEntity communicationLogContactEntity = new CommunicationLogContactEntity();
        communicationLogContactEntity.setCommunicationLogId(communicationLogId);
        communicationLogContactEntity.setContactId(contactId);
        return communicationLogContactEntity;
    }

    /**
     * Soft-deletes a follow-up link.
     */
    private void markRemoved(FollowUpContactEntity followUpContactEntity, UUID actorUserId) {
        followUpContactEntity.setStatus(RecordStatus.DELETED);
        followUpContactEntity.setDeletedAt(applicationClock.instant());
        followUpContactEntity.setDeletedBy(actorUserId.toString());
    }

    /**
     * Soft-deletes a conversation link.
     */
    private void markRemoved(CommunicationLogContactEntity communicationLogContactEntity, UUID actorUserId) {
        communicationLogContactEntity.setStatus(RecordStatus.DELETED);
        communicationLogContactEntity.setDeletedAt(applicationClock.instant());
        communicationLogContactEntity.setDeletedBy(actorUserId.toString());
    }
}
