package com.upcraft.crm.engagement.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.TenantId;

import com.upcraft.crm.common.entity.AuditableEntity;

/**
 * One line of a parent record's history timeline. The table is append-only: the runtime database role can add and read
 * rows but never change or remove them, so every column is written once.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "history_event")
public class HistoryEventEntity extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "parent_type", nullable = false, updatable = false)
    private String parentType;

    @Column(name = "parent_id", nullable = false, updatable = false)
    private UUID parentId;

    @Column(name = "event_type", nullable = false, updatable = false)
    private String eventType;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    @Column(name = "actor_user_id", updatable = false)
    private UUID actorUserId;

    @Column(name = "summary", nullable = false, updatable = false)
    private String summary;

    @Column(name = "reference_id", updatable = false)
    private UUID referenceId;
}
