package com.upcraft.crm.inquiry.entity;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.annotations.TenantId;

/**
 * A read-only view of the engagement engine's {@code assignment} table, used for one thing: the inquiry list's "assigned
 * to" filter, which asks whether an inquiry has a live assignment for a person (plan decision 1, option B). The
 * engagement module owns and writes the table; this class never writes it. A deleted assignment is hidden, like
 * everywhere else.
 */
@Getter
@NoArgsConstructor
@Immutable
@Entity
@Table(name = "assignment")
@SQLRestriction("status <> 9")
public class InquiryAssigneeView {

    @Id
    private UUID id;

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
