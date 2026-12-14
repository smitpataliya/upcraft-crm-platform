package com.upcraft.crm.spike;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.upcraft.crm.spike.tenancy.TenantContextHolder;

/**
 * AC-8: background work (outbox relay, jobs) runs on pooled threads. Each task gets its tenant as
 * an explicit parameter, sees only that tenant's rows, and leaves nothing behind on the thread.
 */
class TenantIsolationAsyncTest extends AbstractTenancySpikeTest {

    private static final int TASK_COUNT = 60;
    private static final int WORKER_THREAD_COUNT = 4;
    private static final long TASK_TIMEOUT_SECONDS = 60;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // Sixty interleaved tasks for two tenants on four threads: every task sees only its own tenant.
    @Test
    void concurrentTasks_whenTenantsInterleave_eachTaskSeesOnlyItsOwnTenant()
            throws InterruptedException, ExecutionException, TimeoutException {
        UUID tenantAIdentifier = createTenant("tenant-a");
        UUID tenantBIdentifier = createTenant("tenant-b");
        insertNoteAsSuperuser(tenantAIdentifier, "note of A");
        insertNoteAsSuperuser(tenantBIdentifier, "note of B");
        ExecutorService executorService = Executors.newFixedThreadPool(WORKER_THREAD_COUNT);
        List<Future<Boolean>> taskResults = new ArrayList<>();

        try {
            for (int taskIndex = 0; taskIndex < TASK_COUNT; taskIndex++) {
                UUID taskTenantIdentifier = taskIndex % 2 == 0 ? tenantAIdentifier : tenantBIdentifier;
                taskResults.add(executorService.submit(() -> seesOnlyOwnTenant(taskTenantIdentifier)));
            }
            for (Future<Boolean> taskResult : taskResults) {
                assertThat(taskResult.get(TASK_TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
            }
        } finally {
            executorService.shutdownNow();
        }
    }

    // After a task for tenant A, the same worker thread carries no tenant into the next task.
    @Test
    void workerThread_whenTaskFinished_carriesNoTenantIntoNextTask()
            throws InterruptedException, ExecutionException, TimeoutException {
        UUID tenantAIdentifier = createTenant("tenant-a");
        insertNoteAsSuperuser(tenantAIdentifier, "note of A");
        ExecutorService singleThreadExecutor = Executors.newSingleThreadExecutor();

        try {
            singleThreadExecutor.submit(() -> seesOnlyOwnTenant(tenantAIdentifier))
                    .get(TASK_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            Boolean threadHasNoTenant = singleThreadExecutor
                    .submit(() -> TenantContextHolder.findCurrentTenantIdentifier().isEmpty())
                    .get(TASK_TIMEOUT_SECONDS, TimeUnit.SECONDS);

            assertThat(threadHasNoTenant).isTrue();
        } finally {
            singleThreadExecutor.shutdownNow();
        }
    }

    /**
     * Runs as the given tenant and reports whether rows were visible and all of them belong to that
     * tenant. An empty result must fail: allMatch on an empty list is true, which would let a
     * broken tenant binding that returns nothing pass (weakness found in review 14-12-2026).
     */
    private Boolean seesOnlyOwnTenant(UUID tenantIdentifier) {
        List<UUID> visibleTenantIdentifiers = callAsTenant(tenantIdentifier,
                () -> jdbcTemplate.queryForList("select distinct tenant_id from spike_note", UUID.class));
        return !visibleTenantIdentifiers.isEmpty()
                && visibleTenantIdentifiers.stream().allMatch(tenantIdentifier::equals);
    }
}
