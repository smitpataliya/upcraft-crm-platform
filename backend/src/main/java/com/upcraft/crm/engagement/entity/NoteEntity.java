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
 * A free-text note on a parent record. Notes are added and read in this step; the runtime database role cannot change
 * them yet.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "note")
public class NoteEntity extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "parent_type", nullable = false, updatable = false)
    private String parentType;

    @Column(name = "parent_id", nullable = false, updatable = false)
    private UUID parentId;

    @Column(name = "body", nullable = false, updatable = false)
    private String body;
}
