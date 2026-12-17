package com.upcraft.crm.inquiry;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import jakarta.persistence.EntityManagerFactory;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.common.dto.PageResponseDTO;
import com.upcraft.crm.inquiry.dto.request.InquiryListQueryDTO;
import com.upcraft.crm.inquiry.dto.response.InquiryResponseDTO;
import com.upcraft.crm.inquiry.dto.response.InquirySummaryResponseDTO;
import com.upcraft.crm.inquiry.service.InquiryService;
import com.upcraft.crm.inquiry.support.AbstractInquiryIntegrationTest;

/**
 * Reading the inquiry list or the summary takes a fixed number of statements however many rows a page holds: no query
 * per row (plan M3.1, performance rule). Counted at service level with Hibernate's statistics, which this class
 * switches on, so the sign-in and access lookups of the HTTP path are not part of the count.
 */
class InquiryQueryCountTest extends AbstractInquiryIntegrationTest {

    private static final int SEEDED_INQUIRY_COUNT = 60;
    private static final int SMALL_PAGE_SIZE = 5;
    private static final int LARGE_PAGE_SIZE = 50;
    private static final int BUSINESS_EVERY_NTH_INQUIRY = 3;
    // The tenant binding, the page query, the count query, the status and query type labels, and the business names.
    private static final int MAXIMUM_STATEMENTS_FOR_ONE_LIST_PAGE = 7;
    // The tenant binding, the grouped count by status, and the status items that give each status its group.
    private static final int MAXIMUM_STATEMENTS_FOR_THE_SUMMARY = 5;

    private static final String SEED_INQUIRIES_SQL = """
            insert into inquiry (id, tenant_id, number, source, requester_name, requester_email, company_name,
                                 business_id, query_type_item_id, status_item_id, subject, message)
            select gen_random_uuid(), ?, 'INQ-' || lpad(series.n::text, 6, '0'), 'MANUAL',
                   'Requester ' || series.n, 'requester' || series.n || '@example.test', null,
                   case when series.n % ? = 0 then ? else null end, ?, ?,
                   'Subject ' || series.n, 'Message ' || series.n
            from generate_series(1, ?) as series(n)
            """;

    @Autowired
    private InquiryService inquiryService;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    /**
     * Switches Hibernate's statistics on for this class's application context.
     *
     * @param dynamicPropertyRegistry registry that receives the setting
     */
    @DynamicPropertySource
    static void registerStatisticsProperty(DynamicPropertyRegistry dynamicPropertyRegistry) {
        dynamicPropertyRegistry.add("spring.jpa.properties.hibernate.generate_statistics", () -> "true");
    }

    // A page of 5 and a page of 50 take the same number of statements (no query per row), within the stated limit.
    @Test
    void listInquiries_withSmallAndLargePages_useTheSameFixedNumberOfStatements() throws Exception {
        Workspace workspace = seedWorkspaceWithInquiries("Inquiry Query Count List Workspace");
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();

        statistics.clear();
        PageResponseDTO<InquiryResponseDTO> smallPage = tenantTaskRunner.callAs(workspace.tenantId(),
                () -> inquiryService.listInquiries(listQuery(SMALL_PAGE_SIZE)));
        long smallPageStatements = statistics.getPrepareStatementCount();
        statistics.clear();
        PageResponseDTO<InquiryResponseDTO> largePage = tenantTaskRunner.callAs(workspace.tenantId(),
                () -> inquiryService.listInquiries(listQuery(LARGE_PAGE_SIZE)));
        long largePageStatements = statistics.getPrepareStatementCount();

        assertThat(smallPage.content()).hasSize(SMALL_PAGE_SIZE);
        assertThat(largePage.content()).hasSize(LARGE_PAGE_SIZE);
        assertThat(largePage.content()).anyMatch(inquiry -> inquiry.businessName() != null);
        assertThat(largePageStatements).isEqualTo(smallPageStatements);
        assertThat(largePageStatements).isLessThanOrEqualTo(MAXIMUM_STATEMENTS_FOR_ONE_LIST_PAGE);
    }

    // The summary takes a fixed number of statements however many inquiries exist.
    @Test
    void getSummary_withManyInquiries_usesAFixedNumberOfStatements() throws Exception {
        Workspace workspace = seedWorkspaceWithInquiries("Inquiry Query Count Summary Workspace");
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();

        statistics.clear();
        InquirySummaryResponseDTO summary = tenantTaskRunner.callAs(workspace.tenantId(),
                () -> inquiryService.getSummary());
        long summaryStatements = statistics.getPrepareStatementCount();

        assertThat(summary.totalCount()).isEqualTo(SEEDED_INQUIRY_COUNT);
        assertThat(summaryStatements).isLessThanOrEqualTo(MAXIMUM_STATEMENTS_FOR_THE_SUMMARY);
    }

    /**
     * Builds the list request with no filter, newest first, for one page size.
     */
    private InquiryListQueryDTO listQuery(int pageSize) {
        return new InquiryListQueryDTO(null, null, null, null, null, null, 0, pageSize, null, null);
    }

    /**
     * Creates a seeded workspace and fills it with inquiries written as the database owner, every third one linked to
     * one of two businesses.
     */
    private Workspace seedWorkspaceWithInquiries(String workspaceName) throws Exception {
        Workspace workspace = createSeededWorkspace(workspaceName);
        UUID tenantId = workspace.tenantId();
        JsonNode firstBusiness = createBusiness(workspace.adminBearer(), "First Query Count Business");
        executeSuperuserUpdate(SEED_INQUIRIES_SQL, tenantId, BUSINESS_EVERY_NTH_INQUIRY, idOf(firstBusiness),
                itemIdOf(tenantId, QUERY_TYPE_LIST, "GENERAL"), itemIdOf(tenantId, STATUS_LIST, "NEW"),
                SEEDED_INQUIRY_COUNT);
        return workspace;
    }
}
