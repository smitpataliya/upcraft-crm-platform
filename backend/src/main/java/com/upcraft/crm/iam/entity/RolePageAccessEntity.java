package com.upcraft.crm.iam.entity;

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
import com.upcraft.crm.iam.access.PageCode;

/**
 * One cell row of a role's matrix: what the role may do on one page. A role has at most one row per page;
 * a page with no row, or a row with both flags false, means no access. Rows are never deleted, only updated.
 * The system ADMIN role has no rows. The business id is the tenant column: Hibernate stamps it and
 * Row-Level Security enforces it.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "role_page_access")
public class RolePageAccessEntity extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "role_id", nullable = false, updatable = false)
    private UUID roleId;

    @Enumerated(EnumType.STRING)
    @Column(name = "page_code", nullable = false, updatable = false)
    private PageCode pageCode;

    @Column(name = "can_read", nullable = false)
    private boolean canRead;

    @Column(name = "can_write", nullable = false)
    private boolean canWrite;
}
