package com.upcraft.crm.platform.tenancy;

import java.util.UUID;
import java.util.function.Supplier;

import org.springframework.stereotype.Component;

/**
 * Runs background work (outbox relay, scheduled jobs, async tasks) for one explicit tenant. The
 * tenant is a parameter, never inherited from the thread that submitted the task, so a pooled
 * worker thread cannot run a task for the wrong tenant.
 */
@Component
public class TenantTaskRunner {

    /**
     * Runs the task with the given tenant bound, then restores the thread.
     *
     * @param tenantIdentifier tenant the task works for
     * @param tenantTask the work to run; it may open transactions
     * @param <ResultType> type returned by the task
     * @return whatever the task returns
     */
    public <ResultType> ResultType callAs(UUID tenantIdentifier, Supplier<ResultType> tenantTask) {
        try (TenantScope tenantScope = TenantScope.open(tenantIdentifier)) {
            return tenantTask.get();
        }
    }
}
