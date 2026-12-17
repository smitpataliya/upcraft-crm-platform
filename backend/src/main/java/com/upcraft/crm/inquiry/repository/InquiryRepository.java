package com.upcraft.crm.inquiry.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import com.upcraft.crm.inquiry.entity.InquiryEntity;

/**
 * Access to the inquiries of the current workspace. Hibernate and Row-Level Security limit every query to the tenant
 * bound to the transaction; deleted rows are hidden by the entity.
 */
public interface InquiryRepository extends JpaRepository<InquiryEntity, UUID>,
        JpaSpecificationExecutor<InquiryEntity> {

    /**
     * Counts the live inquiries of each status item, in one grouped query.
     *
     * @return one row per status item that has at least one inquiry
     */
    @Query("select inquiryEntity.statusItemId as statusItemId, count(inquiryEntity) as inquiryCount "
            + "from InquiryEntity inquiryEntity group by inquiryEntity.statusItemId")
    List<InquiryStatusCount> countByStatusItem();

    /**
     * Counts the inquiries that have a status item (so the master-data engine can refuse to delete a used item).
     *
     * @param statusItemId the status item
     * @return the count
     */
    long countByStatusItemId(UUID statusItemId);

    /**
     * Counts the inquiries that have a query type item.
     *
     * @param queryTypeItemId the query type item
     * @return the count
     */
    long countByQueryTypeItemId(UUID queryTypeItemId);
}
