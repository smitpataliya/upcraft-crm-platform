package com.upcraft.crm.spike.note;

import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.TenantId;
import org.hibernate.annotations.UuidGenerator;

/**
 * Spike entity for a tenant-owned row. Carries {@code @TenantId} so Hibernate adds the tenant
 * predicate to queries and stamps the tenant on insert, and a time-ordered (version 7) id.
 * Deviation for the spike: only the columns the tests need are mapped; the audit columns exist in
 * the table with defaults and are mapped in the real entities.
 */
@Entity
@Table(name = "spike_note")
@Getter
@Setter
public class SpikeNoteEntity {

    @Id
    @GeneratedValue
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    private UUID id;

    @TenantId
    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    /**
     * Two notes are equal when they have the same id (workspace entity rule).
     *
     * @param otherObject object to compare with
     * @return true when both are notes with the same non-null id
     */
    @Override
    public boolean equals(Object otherObject) {
        return otherObject instanceof SpikeNoteEntity otherNote
                && id != null
                && Objects.equals(id, otherNote.id);
    }

    /**
     * Hash code based on the id only.
     *
     * @return hash of the id
     */
    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }
}
