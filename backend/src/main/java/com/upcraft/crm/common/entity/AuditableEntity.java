package com.upcraft.crm.common.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;

import lombok.Getter;
import lombok.Setter;
import org.hibernate.Hibernate;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.annotations.UuidGenerator;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import com.upcraft.crm.common.enums.RecordStatus;

/**
 * Base class of every table-backed entity: the UUIDv7 id, the eight mandatory audit columns of the
 * workspace database rule (created/updated/deleted by and at, status, audit tracker) and the version
 * used for optimistic locking. Deleted rows are hidden from normal reads by the restriction below;
 * its literal 9 is {@code RecordStatus.DELETED} (an annotation value cannot call the enum).
 */
@Getter
@Setter
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
@SQLRestriction("status <> 9")
public abstract class AuditableEntity {

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @CreatedBy
    @Column(name = "created_by", updatable = false)
    private String createdBy;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @LastModifiedBy
    @Column(name = "updated_by")
    private String updatedBy;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "deleted_by")
    private String deletedBy;

    @Convert(converter = RecordStatusConverter.class)
    @Column(name = "status", nullable = false)
    private RecordStatus status = RecordStatus.ACTIVE;

    @Column(name = "audit_tracker_id")
    private String auditTrackerId;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    /**
     * Two entities are equal when they are of the same kind and have the same id.
     *
     * @param otherObject the object to compare with
     * @return true when both represent the same row
     */
    @Override
    public boolean equals(Object otherObject) {
        if (this == otherObject) {
            return true;
        }
        if (otherObject == null || Hibernate.getClass(this) != Hibernate.getClass(otherObject)) {
            return false;
        }
        AuditableEntity otherEntity = (AuditableEntity) otherObject;
        return id != null && id.equals(otherEntity.id);
    }

    /**
     * Hash code based on the entity kind only, so it stays stable before and after the id is assigned.
     *
     * @return the hash code
     */
    @Override
    public int hashCode() {
        return Hibernate.getClass(this).hashCode();
    }
}
