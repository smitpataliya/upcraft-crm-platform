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
 * One contact a logged conversation involved. Taking a contact off is a soft delete, so the row stays for the audit.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "communication_log_contact")
public class CommunicationLogContactEntity extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "communication_log_id", nullable = false, updatable = false)
    private UUID communicationLogId;

    @Column(name = "contact_id", nullable = false, updatable = false)
    private UUID contactId;
}
