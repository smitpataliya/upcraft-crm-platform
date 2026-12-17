package com.upcraft.crm.inquiry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

import jakarta.persistence.EntityManagerFactory;

import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import com.upcraft.crm.inquiry.support.AbstractInquiryIntegrationTest;

/**
 * Measures the inquiry list, the search and the summary on a workspace with 100,000 inquiries (plan M3.3, doc 02 target:
 * p95 under 300 ms). This is a measurement, not a regression test: it seeds a large table, so it runs only when the
 * system property {@code inquiry.measure} is {@code true} (for example {@code mvn test -Dtest=InquiryLargeTable*
 * -Dinquiry.measure=true}) and stays out of the normal suite. The rows are written by one SQL statement as the
 * database owner, then the table is analysed so the planner has statistics, as a long-running database would.
 * Requests go through the real HTTP path (sign-in token, access check, tenant binding), one at a time, on one thread;
 * the numbers include MockMvc and the test machine's disk and CPU and are not a production figure.
 */
@EnabledIfSystemProperty(named = "inquiry.measure", matches = "true")
class InquiryLargeTableMeasurementTest extends AbstractInquiryIntegrationTest {

    private static final Logger MEASUREMENT_LOGGER = LoggerFactory.getLogger(InquiryLargeTableMeasurementTest.class);

    private static final int SEEDED_INQUIRY_COUNT = 100_000;
    private static final int ASSIGNED_EVERY_NTH_INQUIRY = 50;
    private static final int WARM_UP_RUNS = 3;
    private static final int MEASURED_RUNS = 20;
    private static final double PERCENTILE_95 = 0.95;
    private static final double NANOS_PER_MILLI = 1_000_000.0;
    // Doc 02: list and detail p95 under 300 ms.
    private static final double LATENCY_TARGET_MILLIS = 300.0;
    private static final int LAST_PAGE_NUMBER = 4_999;
    private static final int PAGE_SIZE = 20;

    private static final String SEED_INQUIRIES_SQL = """
            insert into inquiry (id, tenant_id, number, source, requester_name, requester_email, company_name,
                                 query_type_item_id, status_item_id, subject, message, created_at, updated_at)
            select gen_random_uuid(), ?, 'INQ-' || lpad(series.n::text, 6, '0'), 'MANUAL',
                   'Requester ' || series.n, 'requester' || series.n || '@example.test',
                   'Company ' || (series.n % 500), ?,
                   case when series.n % 5 = 0 then ? else ? end,
                   'Pricing question ' || series.n, 'Message body ' || series.n,
                   now() - (series.n || ' seconds')::interval, now()
            from generate_series(1, ?) as series(n)
            """;

    private static final String SEED_ASSIGNMENTS_SQL = """
            insert into assignment (id, tenant_id, parent_type, parent_id, assignee_user_id)
            select gen_random_uuid(), ?, 'INQUIRY', numbered.id, ?
            from (select id, row_number() over (order by created_at) as row_number
                  from inquiry where tenant_id = ?) as numbered
            where numbered.row_number % ? = 0
            """;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private final List<String> measurementLines = new ArrayList<>();
    private final List<String> targetMisses = new ArrayList<>();

    /**
     * Switches Hibernate's statistics on for this class's application context.
     *
     * @param dynamicPropertyRegistry registry that receives the setting
     */
    @DynamicPropertySource
    static void registerStatisticsProperty(DynamicPropertyRegistry dynamicPropertyRegistry) {
        dynamicPropertyRegistry.add("spring.jpa.properties.hibernate.generate_statistics", () -> "true");
    }

    // Seeds 100,000 inquiries, then times the list, the filters, the search and the summary.
    @Test
    void readInquiries_withOneHundredThousandRows_reportsLatencyAndStatementCounts() throws Exception {
        Workspace workspace = createSeededWorkspace("Inquiry Measurement Workspace");
        UUID tenantId = workspace.tenantId();
        UUID assigneeUserId = newMemberUserId(tenantId);
        UUID assignedStatusId = itemIdOf(tenantId, STATUS_LIST, "ASSIGNED");
        executeSuperuserUpdate(SEED_INQUIRIES_SQL, tenantId, itemIdOf(tenantId, QUERY_TYPE_LIST, "GENERAL"),
                assignedStatusId, itemIdOf(tenantId, STATUS_LIST, "NEW"), SEEDED_INQUIRY_COUNT);
        executeSuperuserUpdate(SEED_ASSIGNMENTS_SQL, tenantId, assigneeUserId, tenantId, ASSIGNED_EVERY_NTH_INQUIRY);
        executeSuperuserUpdate("analyze inquiry");
        executeSuperuserUpdate("analyze assignment");
        assertThat(countStoredInquiries(tenantId)).isEqualTo(SEEDED_INQUIRY_COUNT);
        String bearer = workspace.adminBearer();

        measure("list first page", () -> listPage(bearer, new String[0]));
        measure("list last page (offset 99,980)", () -> listPage(bearer, "page", String.valueOf(LAST_PAGE_NUMBER)));
        measure("filter by status ASSIGNED", () -> listPage(bearer, "status", assignedStatusId.toString()));
        measure("filter by category OPEN", () -> listPage(bearer, "category", "OPEN"));
        measure("filter by assignee", () -> listPage(bearer, "assigneeId", assigneeUserId.toString()));
        measure("search rare name text", () -> listPage(bearer, "q", "requester 9999"));
        measure("search text in every row", () -> listPage(bearer, "q", "pricing"));
        measure("search email prefix", () -> listPage(bearer, "q", "requester77777@"));
        measure("search number prefix", () -> listPage(bearer, "q", "inq-0500"));
        measure("sort by requester name", () -> listPage(bearer, "sortBy", "requesterName", "sortDirection", "ASC"));
        measure("summary", () -> send(getRequest(INQUIRIES_URL + "/summary"), bearer, null)
                .andExpect(status().isOk()).andReturn());

        MEASUREMENT_LOGGER.info("INQUIRY MEASUREMENT, {} inquiries, {} runs per scenario after {} warm-up runs:\n{}",
                SEEDED_INQUIRY_COUNT, MEASURED_RUNS, WARM_UP_RUNS, String.join("\n", measurementLines));
        assertThat(targetMisses).as("scenarios above the %.0f ms p95 target", LATENCY_TARGET_MILLIS).isEmpty();
    }

    /**
     * Asks for one page of the list with the given query parameters (name, value, name, value, ...).
     */
    private MvcResult listPage(String bearer, String... parameterNamesAndValues) throws Exception {
        MockHttpServletRequestBuilder request = getRequest(INQUIRIES_URL).param("size", String.valueOf(PAGE_SIZE));
        for (int parameterIndex = 0; parameterIndex + 1 < parameterNamesAndValues.length; parameterIndex += 2) {
            request.param(parameterNamesAndValues[parameterIndex], parameterNamesAndValues[parameterIndex + 1]);
        }
        return send(request, bearer, null).andExpect(status().isOk()).andReturn();
    }

    /**
     * Runs one scenario a few times to warm up, then times it, and records the median, p95, slowest time, the number
     * of statements of the last run and how many rows the answer says match.
     */
    private void measure(String scenarioName, Callable<MvcResult> scenarioCall) throws Exception {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        for (int warmUpRun = 0; warmUpRun < WARM_UP_RUNS; warmUpRun++) {
            scenarioCall.call();
        }
        double[] elapsedMillis = new double[MEASURED_RUNS];
        long statementCount = 0;
        MvcResult lastResult = null;
        for (int measuredRun = 0; measuredRun < MEASURED_RUNS; measuredRun++) {
            statistics.clear();
            long startedAt = System.nanoTime();
            lastResult = scenarioCall.call();
            elapsedMillis[measuredRun] = (System.nanoTime() - startedAt) / NANOS_PER_MILLI;
            statementCount = statistics.getPrepareStatementCount();
        }
        Arrays.sort(elapsedMillis);
        double medianMillis = elapsedMillis[MEASURED_RUNS / 2];
        double percentile95Millis = elapsedMillis[(int) Math.ceil(PERCENTILE_95 * MEASURED_RUNS) - 1];
        double slowestMillis = elapsedMillis[MEASURED_RUNS - 1];
        JsonNode body = readBody(lastResult);
        String matchCount = body.has("totalElements") ? body.get("totalElements").asString()
                : body.get("totalCount").asString();
        measurementLines.add(String.format("  %-34s median %7.1f ms   p95 %7.1f ms   max %7.1f ms   statements %2d"
                + "   matches %s", scenarioName, medianMillis, percentile95Millis, slowestMillis, statementCount,
                matchCount));
        if (percentile95Millis > LATENCY_TARGET_MILLIS) {
            targetMisses.add(scenarioName + " p95 " + percentile95Millis + " ms");
        }
    }
}
