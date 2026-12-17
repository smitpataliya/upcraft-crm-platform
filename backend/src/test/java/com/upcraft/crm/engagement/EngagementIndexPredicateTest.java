package com.upcraft.crm.engagement;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.upcraft.crm.engagement.support.AbstractEngagementIntegrationTest;

/**
 * Guards the partial indexes of the engagement tables. Every entity adds "status <> 9" to its queries (the soft-delete
 * restriction), and PostgreSQL uses a partial index only when the query's condition implies the index's condition. An
 * index that says "deleted_at IS NULL" is therefore never used by those queries and every list becomes a table scan.
 */
class EngagementIndexPredicateTest extends AbstractEngagementIntegrationTest {

    private static final String ENGAGEMENT_TABLES = "'history_event','note','assignment','follow_up',"
            + "'follow_up_contact','communication_log','communication_log_contact'";

    // No partial index of an engagement table may depend on deleted_at; each must use the same condition as the entities.
    @Test
    void partialIndexes_useTheConditionTheEntitiesAdd() {
        String indexesOnDeletedAt = readSuperuserString("select coalesce(string_agg(indexname, ', '), '') "
                + "from pg_indexes where schemaname = 'public' and tablename in (" + ENGAGEMENT_TABLES + ") "
                + "and indexdef ilike '% where %' and indexdef ilike '%deleted_at%'");
        String partialIndexesWithoutStatusCondition = readSuperuserString("select coalesce(string_agg(indexname, "
                + "', '), '') from pg_indexes where schemaname = 'public' and tablename in (" + ENGAGEMENT_TABLES
                + ") and indexdef ilike '% where %' and indexdef not ilike '%status <> 9%'");
        String partialIndexCount = readSuperuserString("select count(*)::text from pg_indexes "
                + "where schemaname = 'public' and tablename in (" + ENGAGEMENT_TABLES + ") "
                + "and indexdef ilike '% where %'");

        assertThat(indexesOnDeletedAt).as("partial indexes that depend on deleted_at").isEmpty();
        assertThat(partialIndexesWithoutStatusCondition).as("partial indexes without the status condition")
                .isEmpty();
        assertThat(Integer.parseInt(partialIndexCount)).as("the guard must see the partial indexes").isPositive();
    }
}
