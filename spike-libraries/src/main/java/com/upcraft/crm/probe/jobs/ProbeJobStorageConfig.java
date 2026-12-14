package com.upcraft.crm.probe.jobs;

import org.jobrunr.jobs.mappers.JobMapper;
import org.jobrunr.storage.InMemoryStorageProvider;
import org.jobrunr.storage.StorageProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Probe only: gives JobRunr an in-memory job store, because its Spring Boot starter has no
 * automatic fallback and refuses to start without a StorageProvider bean (found by the spike on
 * 14-12-2026). The real platform stores jobs in PostgreSQL.
 */
@Configuration
public class ProbeJobStorageConfig {

    /**
     * Creates the in-memory job store. JobRunr requires its job mapper to be set on a store that
     * is created by hand.
     *
     * @param jobMapper JobRunr's own mapper, provided by its Spring Boot starter
     * @return the storage provider JobRunr will use in the probe
     */
    @Bean
    public StorageProvider storageProvider(JobMapper jobMapper) {
        InMemoryStorageProvider inMemoryStorageProvider = new InMemoryStorageProvider();
        inMemoryStorageProvider.setJobMapper(jobMapper);
        return inMemoryStorageProvider;
    }
}
