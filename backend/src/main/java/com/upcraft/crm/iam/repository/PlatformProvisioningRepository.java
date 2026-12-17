package com.upcraft.crm.iam.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Repository;

/**
 * The only door through which the application creates the two global rows of a new business (the
 * business itself and its buyer account). It calls one database function; the runtime role has no
 * INSERT right on those tables (ADR-0011). Must be called inside a transaction.
 */
@Repository
public class PlatformProvisioningRepository {

    /** Outcome text returned by the function when both rows were created. */
    public static final String OUTCOME_CREATED = "CREATED";
    /** Outcome text returned by the function when the business address is already used. */
    public static final String OUTCOME_SLUG_TAKEN = "SLUG_TAKEN";
    /** Outcome text returned by the function when the email already has an account. */
    public static final String OUTCOME_EMAIL_TAKEN = "EMAIL_TAKEN";

    private static final String CREATE_BUSINESS_SQL =
            "select platform_create_business_and_buyer(?1, ?2, ?3, ?4, ?5, ?6)";

    private static final String FIND_BUSINESS_BY_SLUG_SQL =
            "select id from tenant where slug = ?1 and deleted_at is null";

    private static final String FIND_ACTIVE_BUSINESS_IDS_SQL =
            "select id from tenant where deleted_at is null and lifecycle_status <> 'SUSPENDED' order by id";

    private final EntityManager entityManager;

    /**
     * Creates the repository.
     *
     * @param entityManager the shared entity manager bound to the current transaction
     */
    public PlatformProvisioningRepository(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /**
     * Finds the id of a business by its address name. The business table is global and readable by the
     * runtime role; nothing else about the business is returned.
     *
     * @param businessSlug the address name, lower case
     * @return the business id, or empty when no such business exists
     */
    public Optional<UUID> findBusinessIdBySlug(String businessSlug) {
        List<?> foundIds = entityManager.createNativeQuery(FIND_BUSINESS_BY_SLUG_SQL, UUID.class)
                .setParameter(1, businessSlug)
                .getResultList();
        return foundIds.isEmpty() ? Optional.empty() : Optional.of((UUID) foundIds.get(0));
    }

    /**
     * Lists the ids of the businesses that are not deleted and not suspended, in a stable order. The business table
     * is global and readable by the runtime role; nothing else about the businesses is returned.
     *
     * @return the business ids; empty when there are none
     */
    public List<UUID> findActiveBusinessIds() {
        List<?> foundIds = entityManager.createNativeQuery(FIND_ACTIVE_BUSINESS_IDS_SQL, UUID.class).getResultList();
        return foundIds.stream().map(UUID.class::cast).toList();
    }

    /**
     * Creates one business and one INVITED buyer account without a password.
     *
     * @param tenantId id of the new business
     * @param businessName display name
     * @param businessSlug unique address name (lower case letters, digits, hyphens)
     * @param userId id of the new buyer account
     * @param buyerEmail the buyer's email (stored lower-cased)
     * @param buyerFullName the buyer's display name
     * @return one of the OUTCOME constants; nothing was written unless it is {@link #OUTCOME_CREATED}
     */
    public String createBusinessAndBuyer(UUID tenantId, String businessName, String businessSlug, UUID userId,
            String buyerEmail, String buyerFullName) {
        return (String) entityManager.createNativeQuery(CREATE_BUSINESS_SQL)
                .setParameter(1, tenantId)
                .setParameter(2, businessName)
                .setParameter(3, businessSlug)
                .setParameter(4, userId)
                .setParameter(5, buyerEmail)
                .setParameter(6, buyerFullName)
                .getSingleResult();
    }
}
