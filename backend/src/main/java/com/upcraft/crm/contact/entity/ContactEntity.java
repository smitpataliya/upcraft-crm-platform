package com.upcraft.crm.contact.entity;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.TenantId;
import org.hibernate.type.SqlTypes;

import com.upcraft.crm.common.entity.AuditableEntity;

/**
 * A person at a business (doc 04 section 3.2). Holds personal data of the workspace's customers: never log it or
 * copy it into an audit entry. Hibernate limits every query to the tenant bound to the transaction.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "contact")
public class ContactEntity extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "business_id", nullable = false, updatable = false)
    private UUID businessId;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "email")
    private String email;

    @Column(name = "phone")
    private String phone;

    @Column(name = "linkedin_url")
    private String linkedinUrl;

    @Column(name = "responsibility", nullable = false)
    private String responsibility;

    @Column(name = "remarks")
    private String remarks;

    @Column(name = "working_hours_start")
    private LocalTime workingHoursStart;

    @Column(name = "working_hours_end")
    private LocalTime workingHoursEnd;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "email_unsubscribed", nullable = false)
    private boolean emailUnsubscribed;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "traits", nullable = false, columnDefinition = "text[]")
    private List<String> traits = new ArrayList<>();
}
