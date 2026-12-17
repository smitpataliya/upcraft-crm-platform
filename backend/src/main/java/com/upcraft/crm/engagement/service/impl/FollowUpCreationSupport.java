package com.upcraft.crm.engagement.service.impl;

import java.time.Instant;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.upcraft.crm.common.enums.ErrorCode;
import com.upcraft.crm.common.exception.ConflictException;
import com.upcraft.crm.common.util.TextCleaner;
import com.upcraft.crm.engagement.config.CrmEngagementProperties;
import com.upcraft.crm.engagement.entity.FollowUpEntity;
import com.upcraft.crm.engagement.repository.FollowUpRepository;

/**
 * What the follow-up service needs when it adds a follow-up, whether from a new request or from a reschedule: the limit
 * of follow-ups per parent and the building of a new open follow-up from cleaned text.
 */
@Component
public class FollowUpCreationSupport {

    private final FollowUpRepository followUpRepository;
    private final CrmEngagementProperties crmEngagementProperties;

    /**
     * Creates the helper.
     *
     * @param followUpRepository counts the follow-ups of a parent
     * @param crmEngagementProperties holds the limit of follow-ups per parent
     */
    public FollowUpCreationSupport(FollowUpRepository followUpRepository,
            CrmEngagementProperties crmEngagementProperties) {
        this.followUpRepository = followUpRepository;
        this.crmEngagementProperties = crmEngagementProperties;
    }

    /**
     * Refuses a new follow-up when the parent already holds the most allowed. Must run under the parent's lock.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @throws ConflictException when the parent is at the limit
     */
    public void assertWithinLimit(String parentType, UUID parentId) {
        if (followUpRepository.countByParentTypeAndParentId(parentType, parentId)
                >= crmEngagementProperties.maxFollowUpsPerParent()) {
            throw new ConflictException(ErrorCode.ENGAGEMENT_LIMIT_REACHED,
                    "Follow-up limit reached. parentType=" + parentType + ", parentId=" + parentId);
        }
    }

    /**
     * Builds a new open follow-up from cleaned text.
     *
     * @param parentType the kind of parent
     * @param parentId the parent
     * @param subject what it is about
     * @param description more detail, or null
     * @param modeItemId the follow-up mode
     * @param scheduledAt when it is due
     * @param assigneeUserId the member who must do it
     * @return the new, unsaved follow-up
     */
    public FollowUpEntity newFollowUp(String parentType, UUID parentId, String subject, String description,
            UUID modeItemId, Instant scheduledAt, UUID assigneeUserId) {
        FollowUpEntity followUpEntity = new FollowUpEntity();
        followUpEntity.setParentType(parentType);
        followUpEntity.setParentId(parentId);
        followUpEntity.setSubject(TextCleaner.required(subject));
        followUpEntity.setDescription(TextCleaner.optional(description));
        followUpEntity.setModeItemId(modeItemId);
        followUpEntity.setScheduledAt(scheduledAt);
        followUpEntity.setAssigneeUserId(assigneeUserId);
        return followUpEntity;
    }
}
