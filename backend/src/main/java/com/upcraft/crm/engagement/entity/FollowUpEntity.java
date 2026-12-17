package com.upcraft.crm.engagement.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.TenantId;

import com.upcraft.crm.common.entity.AuditableEntity;
import com.upcraft.crm.engagement.enums.FollowUpStatus;

/**
 * Something to do on a parent record on a date. The mode and outcome are list items; the database holds the list code
 * in generated columns and checks it against the item, so no code here maps them.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "follow_up")
public class FollowUpEntity extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "parent_type", nullable = false, updatable = false)
    private String parentType;

    @Column(name = "parent_id", nullable = false, updatable = false)
    private UUID parentId;

    @Column(name = "subject", nullable = false)
    private String subject;

    @Column(name = "description")
    private String description;

    @Column(name = "mode_item_id", nullable = false)
    private UUID modeItemId;

    @Column(name = "scheduled_at", nullable = false)
    private Instant scheduledAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "follow_up_status", nullable = false)
    private FollowUpStatus followUpStatus = FollowUpStatus.SCHEDULED;

    @Column(name = "assignee_user_id", nullable = false)
    private UUID assigneeUserId;

    @Column(name = "outcome_item_id")
    private UUID outcomeItemId;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "completed_by_user_id")
    private UUID completedByUserId;

    @Column(name = "completion_note")
    private String completionNote;

    @Column(name = "previous_follow_up_id", updatable = false)
    private UUID previousFollowUpId;
}
