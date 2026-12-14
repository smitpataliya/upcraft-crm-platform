package com.upcraft.crm.spike;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import lombok.extern.slf4j.Slf4j;

/**
 * S8: measures what Row-Level Security costs on a realistic table (one million rows, 100 tenants).
 * Each query is timed three ways: BASELINE (superuser, so no RLS, explicit tenant predicate),
 * RLS ONLY (application role, no predicate in the SQL) and BOTH (application role plus explicit
 * predicate, which is what the real application does through Hibernate). Query plans are captured
 * and checked for index use. No speed target was agreed, so numbers are reported, not asserted.
 * The report is written to target/rls-overhead-report.txt. Skipped by default (tag "performance").
 * Indicative only: it runs in a Docker Desktop VM with random (not version 7) primary keys.
 */
@Slf4j
@Tag("performance")
class RlsOverheadMeasurementTest extends AbstractTenancySpikeTest {

    private static final int TENANT_COUNT = 100;
    private static final int ROWS_PER_TENANT = 10_000;
    private static final int WARMUP_ITERATIONS = 50;
    private static final int MEASURED_ITERATIONS = 300;
    private static final String MEASURED_TENANT_NAME = "perf-tenant-1";
    private static final Path REPORT_PATH = Path.of("target", "rls-overhead-report.txt");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    /**
     * Fills the tenant and note tables as superuser with deterministic, evenly spread data, then
     * refreshes statistics. Called from the test body, not from a before-all hook: the tables are
     * created by Flyway when the Spring context loads, which happens after before-all hooks.
     */
    private static void generatePerformanceData() throws SQLException {
        try (Connection superuserConnection = openSuperuserConnection();
                Statement dataStatement = superuserConnection.createStatement()) {
            dataStatement.execute(String.format(
                    "insert into tenant (id, name) select gen_random_uuid(), 'perf-tenant-' || tenant_number "
                            + "from generate_series(1, %d) as tenant_number", TENANT_COUNT));
            dataStatement.execute(String.format("""
                    insert into spike_note (id, tenant_id, title, created_at)
                    select gen_random_uuid(), perf_tenant.id, 'note ' || note_number,
                           now() - (note_number || ' seconds')::interval
                      from tenant perf_tenant, generate_series(1, %d) as note_number
                     where perf_tenant.name like 'perf-tenant-%%'
                    """, ROWS_PER_TENANT));
            dataStatement.execute("analyze spike_note");
        }
    }

    // Times the queries three ways, writes the report, then checks results match and indexes are used.
    @Test
    void rlsOverhead_whenQueriesRunWithAndWithoutPolicy_reportsTimingsAndKeepsIndexUsage() throws Exception {
        generatePerformanceData();
        List<String> findings = new ArrayList<>();
        StringBuilder reportBuilder = new StringBuilder();
        try (Connection superuserConnection = openSuperuserConnection()) {
            JdbcTemplate superuserJdbcTemplate = new JdbcTemplate(new SingleConnectionDataSource(superuserConnection, true));
            UUID tenantIdentifier = superuserJdbcTemplate.queryForObject(
                    "select id from tenant where name = ?", UUID.class, MEASURED_TENANT_NAME);
            reportBuilder.append(describeEnvironment(superuserJdbcTemplate));
            for (MeasuredQuery measuredQuery : buildMeasuredQueries(superuserJdbcTemplate, tenantIdentifier)) {
                reportBuilder.append(measureQuery(superuserJdbcTemplate, measuredQuery, tenantIdentifier, findings));
            }
            reportBuilder.append(measureTransactionOverhead(tenantIdentifier));
        }
        writeReport(reportBuilder.toString());

        assertThat(findings).isEmpty();
    }

    /** One query to measure, with the SQL and arguments for the variant without and with an explicit tenant predicate. */
    private record MeasuredQuery(String name, boolean mustUseIndex, String sqlWithoutPredicate,
            List<Object[]> argumentsWithoutPredicate, String sqlWithPredicate, List<Object[]> argumentsWithPredicate) {
    }

    /** Builds the three queries: point lookup by id, first page ordered by time, and count. */
    private List<MeasuredQuery> buildMeasuredQueries(JdbcTemplate superuserJdbcTemplate, UUID tenantIdentifier) {
        List<UUID> noteIdentifiers = superuserJdbcTemplate.queryForList(
                "select id from spike_note where tenant_id = ? limit ?", UUID.class,
                tenantIdentifier, MEASURED_ITERATIONS);
        List<Object[]> idOnlyArguments = noteIdentifiers.stream().map(noteIdentifier -> new Object[] {noteIdentifier}).toList();
        List<Object[]> idAndTenantArguments = noteIdentifiers.stream()
                .map(noteIdentifier -> new Object[] {noteIdentifier, tenantIdentifier}).toList();
        List<Object[]> noArguments = List.<Object[]>of(new Object[0]);
        List<Object[]> tenantArgument = List.<Object[]>of(new Object[] {tenantIdentifier});
        return List.of(
                new MeasuredQuery("point lookup by id", true,
                        "select id, title from spike_note where id = ?", idOnlyArguments,
                        "select id, title from spike_note where id = ? and tenant_id = ?", idAndTenantArguments),
                new MeasuredQuery("first page, newest first, 50 rows", true,
                        "select id, title from spike_note order by created_at desc limit 50", noArguments,
                        "select id, title from spike_note where tenant_id = ? order by created_at desc limit 50",
                        tenantArgument),
                new MeasuredQuery("count of one tenant's rows", false,
                        "select count(*) from spike_note", noArguments,
                        "select count(*) from spike_note where tenant_id = ?", tenantArgument));
    }

    /** Times one query in all three variants, captures plans, checks correctness, and returns the report section. */
    private String measureQuery(JdbcTemplate superuserJdbcTemplate, MeasuredQuery measuredQuery,
            UUID tenantIdentifier, List<String> findings) {
        TimingSummary baselineSummary = TimingStatistics.summarize(timeRepeatedly(
                superuserJdbcTemplate, measuredQuery.sqlWithPredicate(), measuredQuery.argumentsWithPredicate()));
        TimingSummary rlsOnlySummary = TimingStatistics.summarize(callAsTenant(tenantIdentifier, () -> timeRepeatedly(
                jdbcTemplate, measuredQuery.sqlWithoutPredicate(), measuredQuery.argumentsWithoutPredicate())));
        TimingSummary bothSummary = TimingStatistics.summarize(callAsTenant(tenantIdentifier, () -> timeRepeatedly(
                jdbcTemplate, measuredQuery.sqlWithPredicate(), measuredQuery.argumentsWithPredicate())));
        checkSameResult(superuserJdbcTemplate, measuredQuery, tenantIdentifier, findings);
        String rlsOnlyPlan = readPlan(tenantIdentifier, measuredQuery.sqlWithoutPredicate(), measuredQuery.argumentsWithoutPredicate());
        String bothPlan = readPlan(tenantIdentifier, measuredQuery.sqlWithPredicate(), measuredQuery.argumentsWithPredicate());
        checkIndexUse(measuredQuery, rlsOnlyPlan, bothPlan, findings);
        return String.format(Locale.ROOT, """
                == %s ==
                BASELINE (no RLS, explicit predicate): %s
                RLS ONLY (no predicate in SQL):        %s   [x%.2f of baseline]
                BOTH (RLS + explicit predicate):       %s   [x%.2f of baseline]
                plan, RLS only:
                %s
                plan, both:
                %s

                """, measuredQuery.name(), baselineSummary.describe(),
                rlsOnlySummary.describe(), rlsOnlySummary.medianRatioTo(baselineSummary),
                bothSummary.describe(), bothSummary.medianRatioTo(baselineSummary), rlsOnlyPlan, bothPlan);
    }

    /** Runs the query warm-up times without recording, then measures it and returns the durations in milliseconds. */
    private List<Double> timeRepeatedly(JdbcTemplate queryTemplate, String sql, List<Object[]> argumentSets) {
        for (int warmupIndex = 0; warmupIndex < WARMUP_ITERATIONS; warmupIndex++) {
            queryTemplate.queryForList(sql, argumentSets.get(warmupIndex % argumentSets.size()));
        }
        List<Double> durationsMillis = new ArrayList<>();
        for (int measuredIndex = 0; measuredIndex < MEASURED_ITERATIONS; measuredIndex++) {
            Object[] arguments = argumentSets.get(measuredIndex % argumentSets.size());
            long startNanos = System.nanoTime();
            queryTemplate.queryForList(sql, arguments);
            durationsMillis.add((System.nanoTime() - startNanos) / 1_000_000.0);
        }
        return durationsMillis;
    }

    /** Checks that the RLS-only query returns exactly what the baseline query returns for the first argument set. */
    private void checkSameResult(JdbcTemplate superuserJdbcTemplate, MeasuredQuery measuredQuery,
            UUID tenantIdentifier, List<String> findings) {
        List<Map<String, Object>> baselineRows = superuserJdbcTemplate.queryForList(
                measuredQuery.sqlWithPredicate(), measuredQuery.argumentsWithPredicate().get(0));
        List<Map<String, Object>> rlsRows = callAsTenant(tenantIdentifier, () -> jdbcTemplate.queryForList(
                measuredQuery.sqlWithoutPredicate(), measuredQuery.argumentsWithoutPredicate().get(0)));
        if (!baselineRows.equals(rlsRows)) {
            findings.add(String.format("Result differs under RLS for: %s", measuredQuery.name()));
        }
    }

    /** Returns the executed plan (with timings) of the query as text, run as the application role for the tenant. */
    private String readPlan(UUID tenantIdentifier, String sql, List<Object[]> argumentSets) {
        List<String> planLines = callAsTenant(tenantIdentifier, () -> jdbcTemplate.queryForList(
                String.format("explain (analyze, buffers) %s", sql), String.class, argumentSets.get(0)));
        return String.join(System.lineSeparator(), planLines);
    }

    /** Records a finding when an index-dependent query falls back to a full table scan under RLS. */
    private void checkIndexUse(MeasuredQuery measuredQuery, String rlsOnlyPlan, String bothPlan, List<String> findings) {
        if (measuredQuery.mustUseIndex() && (rlsOnlyPlan.contains("Seq Scan on spike_note")
                || bothPlan.contains("Seq Scan on spike_note"))) {
            findings.add(String.format("Full table scan under RLS for: %s", measuredQuery.name()));
        }
    }

    /** Measures what one transaction costs with and without the tenant binding (the set_config round trip). */
    private String measureTransactionOverhead(UUID tenantIdentifier) {
        TimingSummary withoutTenantSummary = TimingStatistics.summarize(timeTransactions(null));
        TimingSummary withTenantSummary = TimingStatistics.summarize(timeTransactions(tenantIdentifier));
        return String.format(Locale.ROOT, """
                == one empty transaction (select 1) ==
                no tenant bound (no set_config): %s
                tenant bound (set_config runs): %s   [x%.2f]

                """, withoutTenantSummary.describe(), withTenantSummary.describe(),
                withTenantSummary.medianRatioTo(withoutTenantSummary));
    }

    /** Times whole transactions; a null tenant means no tenant is bound for them. */
    private List<Double> timeTransactions(UUID tenantIdentifierOrNull) {
        List<Double> durationsMillis = new ArrayList<>();
        for (int iterationIndex = 0; iterationIndex < WARMUP_ITERATIONS + MEASURED_ITERATIONS; iterationIndex++) {
            long startNanos = System.nanoTime();
            runEmptyTransaction(tenantIdentifierOrNull);
            if (iterationIndex >= WARMUP_ITERATIONS) {
                durationsMillis.add((System.nanoTime() - startNanos) / 1_000_000.0);
            }
        }
        return durationsMillis;
    }

    /** Runs one transaction that selects 1, with the tenant bound when one is given. */
    private void runEmptyTransaction(UUID tenantIdentifierOrNull) {
        if (tenantIdentifierOrNull == null) {
            transactionTemplate.execute(transactionStatus -> jdbcTemplate.queryForObject("select 1", Integer.class));
            return;
        }
        callAsTenant(tenantIdentifierOrNull, () -> jdbcTemplate.queryForObject("select 1", Integer.class));
    }

    /** Describes the data set and the database version at the top of the report. */
    private String describeEnvironment(JdbcTemplate superuserJdbcTemplate) {
        String databaseVersion = superuserJdbcTemplate.queryForObject("select version()", String.class);
        Long noteCount = superuserJdbcTemplate.queryForObject("select count(*) from spike_note", Long.class);
        return String.format(Locale.ROOT, """
                RLS overhead report (indicative: Docker Desktop VM, random UUID keys, one measured tenant)
                database: %s
                rows in spike_note: %d across %d tenants; %d warm-up and %d measured runs per variant

                """, databaseVersion, noteCount, TENANT_COUNT, WARMUP_ITERATIONS, MEASURED_ITERATIONS);
    }

    /** Logs the report and writes it to the target folder. */
    private void writeReport(String reportText) throws IOException {
        log.info("{}{}", System.lineSeparator(), reportText);
        Files.writeString(REPORT_PATH, reportText);
    }
}
