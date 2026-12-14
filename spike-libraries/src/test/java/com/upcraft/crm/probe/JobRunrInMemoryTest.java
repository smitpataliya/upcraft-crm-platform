package com.upcraft.crm.probe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.UUID;

import org.jobrunr.scheduling.JobScheduler;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.upcraft.crm.probe.jobs.ProbeJobService;

/**
 * S1: JobRunr must start on Spring Boot 4.0.10 and run a job with an explicit parameter. Tenant
 * ids will reach background jobs this way. This check uses JobRunr's in-memory storage; storage in
 * PostgreSQL needs Docker and is a separate check.
 */
@SpringBootTest
class JobRunrInMemoryTest {

    private static final Duration JOB_TIMEOUT = Duration.ofSeconds(60);

    @Autowired
    private JobScheduler jobScheduler;

    @Autowired
    private ProbeJobService probeJobService;

    // An enqueued job is picked up by the background server and receives its UUID parameter.
    @Test
    void enqueuedJob_whenBackgroundServerRuns_executesWithItsExplicitParameter() {
        UUID explicitIdentifier = UUID.randomUUID();
        int executionsBefore = probeJobService.getExecutionCount();

        jobScheduler.enqueue(() -> probeJobService.runProbeJob(explicitIdentifier));

        await().atMost(JOB_TIMEOUT).until(() -> probeJobService.getExecutionCount() > executionsBefore);
        assertThat(probeJobService.getLastReceivedIdentifier()).isEqualTo(explicitIdentifier);
    }
}
