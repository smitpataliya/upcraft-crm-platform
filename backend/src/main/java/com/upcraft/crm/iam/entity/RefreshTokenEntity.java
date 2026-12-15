package com.upcraft.crm.iam.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import com.upcraft.crm.common.entity.AuditableEntity;

/**
 * One refresh token of one login session. Only the SHA-256 hash of the token is stored. Tokens of
 * one session share a family id; using a token twice revokes the whole family. The table is owned by
 * a user, not by a business, so it carries active_tenant_id (the business chosen for the session)
 * and no tenant column.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "refresh_token")
public class RefreshTokenEntity extends AuditableEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "family_id", nullable = false, updatable = false)
    private UUID familyId;

    @Column(name = "token_hash", nullable = false, updatable = false, length = 64)
    private String tokenHash;

    @Column(name = "active_tenant_id", updatable = false)
    private UUID activeTenantId;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "rotated_at")
    private Instant rotatedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;
}
