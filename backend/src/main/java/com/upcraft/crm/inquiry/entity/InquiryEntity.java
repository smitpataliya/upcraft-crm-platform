package com.upcraft.crm.inquiry.entity;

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
import com.upcraft.crm.inquiry.enums.InquirySource;

/**
 * An incoming request for contact (doc 04). The requester's name, email, phone, the subject and the message are fixed
 * when the inquiry is created and never change; staff change the business link, the query type, the company name, the
 * status and the closing fields. Hibernate limits every query to the tenant bound to the transaction.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "inquiry")
public class InquiryEntity extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "number", nullable = false, updatable = false)
    private String number;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, updatable = false)
    private InquirySource source;

    @Column(name = "requester_name", nullable = false, updatable = false)
    private String requesterName;

    @Column(name = "requester_email", nullable = false, updatable = false)
    private String requesterEmail;

    @Column(name = "requester_phone", updatable = false)
    private String requesterPhone;

    @Column(name = "company_name")
    private String companyName;

    @Column(name = "business_id")
    private UUID businessId;

    @Column(name = "query_type_item_id", nullable = false)
    private UUID queryTypeItemId;

    @Column(name = "status_item_id", nullable = false)
    private UUID statusItemId;

    @Column(name = "subject", nullable = false, updatable = false)
    private String subject;

    @Column(name = "message", nullable = false, updatable = false)
    private String message;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "closed_by_user_id")
    private UUID closedByUserId;

    @Column(name = "closed_reason")
    private String closedReason;
}
