package com.upcraft.crm.master.entity;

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
 * One item of one list in one business (for example the status "In progress"). Workflow code uses the code of a
 * system item or the category, never the label, which a business may rename. Hibernate limits every query to the
 * tenant bound to the transaction.
 */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "master_item")
public class MasterItemEntity extends AuditableEntity {

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "type_code", nullable = false, updatable = false)
    private String typeCode;

    @Column(name = "code", nullable = false)
    private String code;

    @Column(name = "label", nullable = false)
    private String label;

    @Column(name = "category")
    private String category;

    @Column(name = "color")
    private String color;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "is_system", nullable = false, updatable = false)
    private boolean systemItem;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;
}
