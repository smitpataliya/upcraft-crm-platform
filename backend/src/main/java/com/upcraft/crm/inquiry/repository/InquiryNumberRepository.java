package com.upcraft.crm.inquiry.repository;

import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Repository;

/**
 * Hands out the next inquiry number of a workspace. One statement creates the counter row on first use or adds one to
 * it, and returns the value it took. The row stays locked until the caller's transaction ends, so two creates of one
 * workspace take turns, and a create that rolls back gives its number back: numbers have no gaps.
 */
@Repository
public class InquiryNumberRepository {

    private static final String ALLOCATE_NUMBER_SQL = "insert into inquiry_number_seq (tenant_id, next_value) "
            + "values (cast(?1 as uuid), 2) "
            + "on conflict (tenant_id) do update set next_value = inquiry_number_seq.next_value + 1, "
            + "updated_at = now() returning next_value - 1";

    private final EntityManager entityManager;

    /**
     * Creates the repository.
     *
     * @param entityManager the entity manager of the current transaction
     */
    public InquiryNumberRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /**
     * Takes the next sequence value of a workspace. Must run inside the write transaction that stores the inquiry.
     *
     * @param tenantId the workspace
     * @return the value taken, starting at 1
     */
    public long allocateNextValue(UUID tenantId) {
        Number allocatedValue = (Number) entityManager.createNativeQuery(ALLOCATE_NUMBER_SQL)
                .setParameter(1, tenantId.toString())
                .getSingleResult();
        return allocatedValue.longValue();
    }
}
