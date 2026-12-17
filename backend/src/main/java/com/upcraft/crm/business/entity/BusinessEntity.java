package com.upcraft.crm.business.entity;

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
 * An organization the workspace sells to (doc 04 section 3.2). Not to be confused with the tenant, which is the
 * buyer's own company. Hibernate limits every query to the tenant bound to the transaction.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "business")
public class BusinessEntity extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "name", nullable = false)
    private String name;

    @Column(name = "website")
    private String website;

    @Column(name = "email")
    private String email;

    @Column(name = "phone_primary")
    private String phonePrimary;

    @Column(name = "phone_secondary")
    private String phoneSecondary;

    @Column(name = "address_line")
    private String addressLine;

    @Column(name = "city")
    private String city;

    @Column(name = "state")
    private String state;

    @Column(name = "country")
    private String country;

    @Column(name = "industry")
    private String industry;

    @Column(name = "services")
    private String services;

    @Column(name = "code")
    private String code;

    @Column(name = "external_ref")
    private String externalRef;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;
}
