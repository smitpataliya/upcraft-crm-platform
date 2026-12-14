package com.upcraft.crm.probe.jobs;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Service;

/**
 * Bean that JobRunr calls when a background job runs. Counts executions and remembers the
 * parameter it received, so the test can prove the job really ran with its explicit argument
 * (the way tenant ids will be passed to jobs).
 */
@Service
public class ProbeJobService {

    private final AtomicInteger executionCount = new AtomicInteger();
    private volatile UUID lastReceivedIdentifier;

    /**
     * Job body: records that it ran and what identifier it was given.
     *
     * @param explicitIdentifier identifier passed as a job parameter
     */
    public void runProbeJob(UUID explicitIdentifier) {
        lastReceivedIdentifier = explicitIdentifier;
        executionCount.incrementAndGet();
    }

    /**
     * Returns how many times the job body ran.
     *
     * @return the execution count
     */
    public int getExecutionCount() {
        return executionCount.get();
    }

    /**
     * Returns the identifier the job body received last.
     *
     * @return the identifier, or null if the job never ran
     */
    public UUID getLastReceivedIdentifier() {
        return lastReceivedIdentifier;
    }
}
