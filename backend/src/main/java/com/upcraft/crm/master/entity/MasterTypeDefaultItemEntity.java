package com.upcraft.crm.master.entity;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * One system item that every business gets for a list (the seed). Written only by Flyway; the application reads it
 * when it adds the missing system items to a business.
 */
@Getter
@NoArgsConstructor
@Entity
@Table(name = "master_type_default_item")
public class MasterTypeDefaultItemEntity {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "type_code", nullable = false, updatable = false)
    private String typeCode;

    @Column(name = "code", nullable = false, updatable = false)
    private String code;

    @Column(name = "label", nullable = false, updatable = false)
    private String label;

    @Column(name = "category", updatable = false)
    private String category;

    @Column(name = "color", updatable = false)
    private String color;

    @Column(name = "sort_order", nullable = false, updatable = false)
    private int sortOrder;
}
