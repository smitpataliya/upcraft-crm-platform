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
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import com.upcraft.crm.spike.note.SpikeNoteEntity;
import com.upcraft.crm.spike.note.SpikeNoteRepository;
import com.upcraft.crm.spike.tenancy.TenantContextHolder;

/**
 * S5 / AC-8 on virtual threads. JobRunr runs jobs on virtual threads (found in spike S1), so the
 * tenant handling must hold there: a virtual thread keeps its own tenant while it is unmounted
 * and remounted, and a thread started from a tenant scope must not inherit that tenant.
 */
class TenantIsolationVirtualThreadTest extends AbstractTenancySpikeTest {

    private static final int TASK_COUNT = 200;
    private static final long TASK_TIMEOUT_SECONDS = 60;
    private static final long YIELD_MILLIS = 5;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private SpikeNoteRepository spikeNoteRepository;

    // Premise check: the executor used below really gives virtual threads.
    @Test
    void virtualThreadExecutor_whenTaskIsSubmitted_runsOnAVirtualThread()
            throws InterruptedException, ExecutionException, TimeoutException {
        try (ExecutorService virtualThreadExecutor = Executors.newVirtualThreadPerTaskExecutor()) {
            Boolean ranOnVirtualThread = virtualThreadExecutor
                    .submit(() -> Thread.currentThread().isVirtual())
                    .get(TASK_TIMEOUT_SECONDS, TimeUnit.SECONDS);

            assertThat(ranOnVirtualThread).isTrue();
        }
    }

    // 200 interleaved tasks on virtual threads, each reading by JDBC and by repository with a
    // yield in between: every read returns rows, and only the task's own tenant's rows.
    @Test
    void concurrentVirtualThreadTasks_whenTenantsInterleave_eachTaskSeesOnlyItsOwnNonEmptyRows()
            throws InterruptedException, ExecutionException, TimeoutException {
        UUID tenantAIdentifier = createTenant("tenant-a");
        UUID tenantBIdentifier = createTenant("tenant-b");
        insertNoteAsSuperuser(tenantAIdentifier, "note of A");
        insertNoteAsSuperuser(tenantBIdentifier, "note of B");
        List<Future<Boolean>> taskResults = new ArrayList<>();

        try (ExecutorService virtualThreadExecutor = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int taskIndex = 0; taskIndex < TASK_COUNT; taskIndex++) {
                UUID taskTenantIdentifier = taskIndex % 2 == 0 ? tenantAIdentifier : tenantBIdentifier;
                taskResults.add(virtualThreadExecutor.submit(
                        () -> callAsTenant(taskTenantIdentifier, () -> readAcrossYield(taskTenantIdentifier))));
            }
            for (Future<Boolean> taskResult : taskResults) {
                assertThat(taskResult.get(TASK_TIMEOUT_SECONDS, TimeUnit.SECONDS)).isTrue();
            }
        }
    }

    // A thread started inside a tenant scope, virtual or platform, does not inherit the tenant.
    @Test
    void childThread_whenStartedInsideTenantScope_doesNotInheritTheTenant() {
        UUID tenantAIdentifier = createTenant("tenant-a");

        Boolean verified = tenantTaskRunner.callAs(tenantAIdentifier,
                () -> verifyChildThreadsHaveNoTenant(tenantAIdentifier));

        assertThat(verified).isTrue();
    }

    /** Reads before and after a yield and reports whether both reads were non-empty and only own-tenant. */
    private Boolean readAcrossYield(UUID tenantIdentifier) {
        List<UUID> tenantsBeforeYield =
                jdbcTemplate.queryForList("select distinct tenant_id from spike_note", UUID.class);
        yieldVirtualThread();
        List<UUID> tenantsAfterYield = spikeNoteRepository.findAll().stream()
                .map(SpikeNoteEntity::getTenantId).distinct().toList();
        return containsOnly(tenantsBeforeYield, tenantIdentifier) && containsOnly(tenantsAfterYield, tenantIdentifier);
    }

    /** True only when the list is not empty and every entry equals the expected tenant (empty must not pass). */
    private boolean containsOnly(List<UUID> tenantIdentifiers, UUID expectedTenantIdentifier) {
        return !tenantIdentifiers.isEmpty() && tenantIdentifiers.stream().allMatch(expectedTenantIdentifier::equals);
    }

    /** Sleeps briefly so the virtual thread unmounts from its carrier thread and mounts again later. */
    private void yieldVirtualThread() {
        try {
            Thread.sleep(YIELD_MILLIS);
        } catch (InterruptedException interruption) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while yielding", interruption);
        }
    }

    /** Checks the parent has its tenant, and that both a virtual and a platform child have none. */
    private Boolean verifyChildThreadsHaveNoTenant(UUID tenantIdentifier) {
        boolean parentHasTenant = TenantContextHolder.findCurrentTenantIdentifier()
                .map(tenantIdentifier::equals).orElse(false);
        return parentHasTenant
                && childHasNoTenant(Thread.ofVirtual())
                && childHasNoTenant(Thread.ofPlatform());
    }

    /** Starts a thread from the builder and reports whether it saw no tenant. */
    private boolean childHasNoTenant(Thread.Builder threadBuilder) {
        AtomicBoolean childSawNoTenant = new AtomicBoolean(false);
        Thread childThread = threadBuilder.unstarted(
                () -> childSawNoTenant.set(TenantContextHolder.findCurrentTenantIdentifier().isEmpty()));
        childThread.start();
        try {
            childThread.join();
        } catch (InterruptedException interruption) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for the child thread", interruption);
        }
        return childSawNoTenant.get();
    }
}
