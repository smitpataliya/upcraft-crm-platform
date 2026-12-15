package com.upcraft.crm.iam.entity;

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
import com.upcraft.crm.iam.enums.MembershipStatus;

/**
 * Links one user to one business. The business id is the tenant column: Hibernate filters and stamps
 * it automatically (layer 1) and Row-Level Security enforces it in the database (layer 2).
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "tenant_membership")
public class TenantMembershipEntity extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "role_id", nullable = false, updatable = false)
    private UUID roleId;

    @Enumerated(EnumType.STRING)
    @Column(name = "membership_status", nullable = false)
    private MembershipStatus membershipStatus;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;
}
