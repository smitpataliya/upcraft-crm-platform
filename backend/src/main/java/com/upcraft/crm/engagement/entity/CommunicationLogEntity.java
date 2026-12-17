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
import com.upcraft.crm.engagement.enums.CommunicationDirection;

/**
 * A conversation that happened on a parent record (a call, a meeting, an email). The type and outcome are list items;
 * the database holds the list code in generated columns and checks it against the item.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "communication_log")
public class CommunicationLogEntity extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "parent_type", nullable = false, updatable = false)
    private String parentType;

    @Column(name = "parent_id", nullable = false, updatable = false)
    private UUID parentId;

    @Column(name = "type_item_id", nullable = false)
    private UUID typeItemId;

    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false)
    private CommunicationDirection direction;

    @Column(name = "subject", nullable = false)
    private String subject;

    @Column(name = "agenda")
    private String agenda;

    @Column(name = "started_at", nullable = false)
    private Instant startedAt;

    @Column(name = "duration_minutes")
    private Integer durationMinutes;

    @Column(name = "outcome_item_id")
    private UUID outcomeItemId;

    @Column(name = "comment")
    private String comment;

    @Column(name = "logged_by_user_id", nullable = false, updatable = false)
    private UUID loggedByUserId;

    @Column(name = "follow_up_id", updatable = false)
    private UUID followUpId;
}
