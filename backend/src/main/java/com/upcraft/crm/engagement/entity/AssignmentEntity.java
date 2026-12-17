package com.upcraft.crm.engagement.entity;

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
 * A responsible person on a parent record. Removing the person is a soft delete, which frees the place for a later
 * assignment of the same person.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "assignment")
public class AssignmentEntity extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "parent_type", nullable = false, updatable = false)
    private String parentType;

    @Column(name = "parent_id", nullable = false, updatable = false)
    private UUID parentId;

    @Column(name = "assignee_user_id", nullable = false, updatable = false)
    private UUID assigneeUserId;
}
