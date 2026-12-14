package com.upcraft.crm.probe;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the library probe. Exists so the Spring context, Spring Modulith, springdoc and
 * JobRunr can be started inside tests. Not deployed.
 */
@SpringBootApplication
public class ProbeApplication {

    /**
     * Starts the probe application.
     *
     * @param commandLineArguments standard command line arguments (unused)
     */
    public static void main(String[] commandLineArguments) {
        SpringApplication.run(ProbeApplication.class, commandLineArguments);
    }
}
