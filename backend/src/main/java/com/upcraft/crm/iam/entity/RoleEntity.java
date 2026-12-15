package com.upcraft.crm.iam.entity;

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
 * A role of one business. Today only the system ADMIN role is created; the page-access matrix that
 * lets a business define more roles comes with the next step. The business id is the tenant column:
 * Hibernate stamps it and Row-Level Security enforces it.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "role")
public class RoleEntity extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "description")
    private String description;

    @Column(name = "is_system", nullable = false, updatable = false)
    private boolean systemRole;

    @Column(name = "access_version", nullable = false)
    private long accessVersion = 1L;
}
