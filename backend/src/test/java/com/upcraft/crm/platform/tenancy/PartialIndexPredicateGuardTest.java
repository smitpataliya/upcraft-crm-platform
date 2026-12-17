package com.upcraft.crm.platform.tenancy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;

import com.upcraft.crm.business.entity.BusinessEntity;
import com.upcraft.crm.business.repository.BusinessRepository;
import com.upcraft.crm.contact.entity.ContactEntity;
import com.upcraft.crm.contact.repository.ContactRepository;
import com.upcraft.crm.master.entity.MasterItemEntity;
import com.upcraft.crm.master.repository.MasterItemRepository;
import com.upcraft.crm.master.service.MasterSeedService;

/**
 * Guards the six partial indexes repaired by V11 (GP-1): verifies that each repaired index uses {@code status <> 9}
 * instead of {@code deleted_at IS NULL}, that no non-unique index on the soft-deletable CRM tables uses
 * {@code deleted_at} in its predicate, and that PostgreSQL picks the repaired indexes for the real list queries.
 */
class PartialIndexPredicateGuardTest extends AbstractTenancyIntegrationTest {

    private static final List<String> REPAIRED_INDEX_NAMES = List.of(
            "idx_business_tenant_name",
            "idx_business_tenant_active_created",
            "idx_contact_tenant_business",
            "idx_contact_tenant_email",
            "idx_contact_tenant_name",
            "idx_master_item_tenant_type_order");

    private static final List<String> GUARDED_TABLE_NAMES = List.of(
            "business",
            "contact",
            "master_item",
            "follow_up",
            "communication_log",
            "note",
            "assignment",
            "history_event");

    private static final List<String> ALLOWED_UNIQUE_DELETED_AT_INDEXES = List.of(
            "uq_master_item_tenant_type_code");

    private static final String QUERY_TYPE_CODE = "INQUIRY_QUERY_TYPE";
    private static final int TEST_PAGE_SIZE = 20;

    private static final String INDEX_DEFINITION_SQL = """
            select pg_catalog.pg_get_indexdef(indexClass.oid)
              from pg_catalog.pg_class indexClass
              join pg_catalog.pg_namespace schemaNamespace on schemaNamespace.oid = indexClass.relnamespace
             where schemaNamespace.nspname = 'public'
               and indexClass.relkind = 'i'
               and indexClass.relname = ?
            """;

    private static final String NON_UNIQUE_DELETED_AT_INDEXES_SQL = """
            select tableClass.relname || '.' || indexClass.relname
              from pg_catalog.pg_index indexMeta
              join pg_catalog.pg_class indexClass on indexClass.oid = indexMeta.indexrelid
              join pg_catalog.pg_class tableClass on tableClass.oid = indexMeta.indrelid
              join pg_catalog.pg_namespace schemaNamespace on schemaNamespace.oid = tableClass.relnamespace
             where schemaNamespace.nspname = 'public'
               and not indexMeta.indisunique
               and tableClass.relname = any(?)
               and pg_catalog.pg_get_indexdef(indexClass.oid) ~* 'deleted_at'
             order by indexClass.relname
            """;

    private static final String UNIQUE_DELETED_AT_INDEXES_SQL = """
            select indexClass.relname
              from pg_catalog.pg_index indexMeta
              join pg_catalog.pg_class indexClass on indexClass.oid = indexMeta.indexrelid
              join pg_catalog.pg_class tableClass on tableClass.oid = indexMeta.indrelid
              join pg_catalog.pg_namespace schemaNamespace on schemaNamespace.oid = tableClass.relnamespace
             where schemaNamespace.nspname = 'public'
               and indexMeta.indisunique
               and tableClass.relname = any(?)
               and pg_catalog.pg_get_indexdef(indexClass.oid) ~* 'deleted_at'
             order by indexClass.relname
            """;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private BusinessRepository businessRepository;

    @Autowired
    private ContactRepository contactRepository;

    @Autowired
    private MasterItemRepository masterItemRepository;

    @Autowired
    private MasterSeedService masterSeedService;

    /**
     * GP1-1: each of the six repaired indexes exists with {@code status <> 9} and without {@code deleted_at}.
     */
    @Test
    void repairedPartialIndexes_afterMigrations_useStatusPredicateWithoutDeletedAt() {
        for (String indexName : REPAIRED_INDEX_NAMES) {
            List<String> definitions = jdbcTemplate.queryForList(INDEX_DEFINITION_SQL, String.class, indexName);
            assertThat(definitions).as("index %s should exist", indexName).hasSize(1);
            String indexDefinition = definitions.get(0);
            assertThat(indexDefinition).contains("status <> 9");
            assertThat(indexDefinition).doesNotContainIgnoringCase("deleted_at");
        }
    }

    /**
     * GP1-2: no non-unique index on the guarded tables carries {@code deleted_at} in its predicate; only the
     * explicitly allowed unique business-rule index keeps {@code deleted_at IS NULL}.
     */
    @Test
    void guardedTables_whenCatalogChecked_haveNoNonUniqueDeletedAtPartialIndex() {
        String[] tableNamesArray = GUARDED_TABLE_NAMES.toArray(String[]::new);

        List<String> nonUniqueViolations = jdbcTemplate.queryForList(
                NON_UNIQUE_DELETED_AT_INDEXES_SQL, String.class, (Object) tableNamesArray);
        List<String> uniqueDeletedAtIndexes = jdbcTemplate.queryForList(
                UNIQUE_DELETED_AT_INDEXES_SQL, String.class, (Object) tableNamesArray);

        assertThat(nonUniqueViolations).isEmpty();
        assertThat(uniqueDeletedAtIndexes).containsExactlyElementsOf(ALLOWED_UNIQUE_DELETED_AT_INDEXES);
    }

    /**
     * GP1-3: with sequential scans disabled in the transaction, PostgreSQL uses the repaired partial indexes for
     * the real list query shapes of {@code business}, {@code contact} and {@code master_item}.
     */
    @Test
    void listQueries_withSeqScanOff_useRepairedPartialIndexes() {
        UUID tenantId = createTenantFixture("Index Guard Workspace");
        UUID businessId = callAsTenant(tenantId, () -> {
            BusinessEntity businessEntity = new BusinessEntity();
            businessEntity.setName("Acme Index Corp");
            businessEntity.setActive(true);
            BusinessEntity savedBusiness = businessRepository.saveAndFlush(businessEntity);

            ContactEntity contactEntity = new ContactEntity();
            contactEntity.setBusinessId(savedBusiness.getId());
            contactEntity.setFullName("Aarav Mehta");
            contactEntity.setTitle("Director");
            contactEntity.setResponsibility("Buying");
            contactRepository.saveAndFlush(contactEntity);

            masterSeedService.seedMissingItems(tenantId);
            return savedBusiness.getId();
        });

        callAsTenant(tenantId, () -> {
            // Prove the real repository calls succeed on the seeded data.
            assertThat(businessRepository.findAll(
                    (root, query, criteriaBuilder) -> criteriaBuilder.equal(root.get("active"), true),
                    PageRequest.of(0, TEST_PAGE_SIZE,
                            Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))))
                    .getContent()).hasSize(1);
            assertThat(contactRepository.findAll(
                    (root, query, criteriaBuilder) -> criteriaBuilder.equal(root.get("businessId"), businessId),
                    PageRequest.of(0, TEST_PAGE_SIZE,
                            Sort.by(Sort.Direction.ASC, "fullName").and(Sort.by(Sort.Direction.ASC, "id"))))
                    .getContent()).hasSize(1);
            List<MasterItemEntity> masterItems = masterItemRepository
                    .findByTypeCodeOrderBySortOrderAscCodeAsc(QUERY_TYPE_CODE);
            assertThat(masterItems).isNotEmpty();

            jdbcTemplate.execute("SET LOCAL enable_seqscan = off");

            String businessPlan = explainPlan(
                    "explain select b1_0.id from business b1_0 "
                            + "where b1_0.tenant_id = ? and b1_0.is_active = ? and b1_0.status <> 9 "
                            + "order by b1_0.created_at desc, b1_0.id desc fetch first ? rows only",
                    tenantId, true, TEST_PAGE_SIZE);
            assertThat(businessPlan)
                    .contains("idx_business_tenant_active_created")
                    .containsPattern("Index Scan|Index Only Scan|Bitmap Index Scan");

            String contactPlan = explainPlan(
                    "explain select c1_0.id from contact c1_0 "
                            + "where c1_0.tenant_id = ? and c1_0.business_id = ? and c1_0.status <> 9 "
                            + "order by c1_0.full_name, c1_0.id fetch first ? rows only",
                    tenantId, businessId, TEST_PAGE_SIZE);
            assertThat(contactPlan)
                    .containsAnyOf("idx_contact_tenant_business", "idx_contact_tenant_name", "idx_contact_tenant_email")
                    .containsPattern("Index Scan|Index Only Scan|Bitmap Index Scan");

            String masterItemPlan = explainPlan(
                    "explain select m1_0.id from master_item m1_0 "
                            + "where m1_0.tenant_id = ? and m1_0.type_code = ? and m1_0.status <> 9 "
                            + "order by m1_0.sort_order, m1_0.code",
                    tenantId, QUERY_TYPE_CODE);
            assertThat(masterItemPlan)
                    .contains("idx_master_item_tenant_type_order")
                    .containsPattern("Index Scan|Index Only Scan|Bitmap Index Scan");
            return null;
        });
    }

    /**
     * Runs an {@code EXPLAIN} query and joins the plan lines into one inspectable string.
     */
    private String explainPlan(String explainSql, Object... parameters) {
        List<String> planLines = jdbcTemplate.queryForList(explainSql, String.class, parameters);
        return String.join("\n", planLines);
    }
}
