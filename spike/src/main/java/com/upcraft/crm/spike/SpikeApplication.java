package com.upcraft.crm.spike;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the Phase 0 spike. Exists only so the Spring context can start inside the
 * isolation tests; the spike has no web layer and is not deployed.
 */
@SpringBootApplication
public class SpikeApplication {

    /**
     * Starts the spike application.
     *
     * @param commandLineArguments standard command line arguments (unused)
     */
    public static void main(String[] commandLineArguments) {
        SpringApplication.run(SpikeApplication.class, commandLineArguments);
    }
}
