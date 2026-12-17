package com.upcraft.crm.master.entity;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The definition of one simple list, the same for every business. Written only by Flyway; the application reads it.
 */
@Getter
@NoArgsConstructor
@Entity
@Table(name = "master_type")
public class MasterTypeEntity {

    @Id
    @Column(name = "code", nullable = false, updatable = false)
    private String code;

    @Column(name = "name", nullable = false, updatable = false)
    private String name;

    @Column(name = "category_required", nullable = false, updatable = false)
    private boolean categoryRequired;

    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "categories", nullable = false, updatable = false, columnDefinition = "text[]")
    private List<String> categories = new ArrayList<>();

    @Column(name = "supports_color", nullable = false, updatable = false)
    private boolean supportsColor;

    @Column(name = "page_code", nullable = false, updatable = false)
    private String pageCode;

    @Column(name = "sort_order", nullable = false, updatable = false)
    private int sortOrder;
}
