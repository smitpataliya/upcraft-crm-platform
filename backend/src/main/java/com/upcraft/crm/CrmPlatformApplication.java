package com.upcraft.crm;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the CRM platform backend. A modular monolith: each business area is a top-level
 * package under this one (see docs/03-architecture.md, section 12, and ADR-0001).
 */
@SpringBootApplication
public class CrmPlatformApplication {

    /**
     * Starts the application.
     *
     * @param commandLineArguments the arguments given on the command line
     */
    public static void main(String[] commandLineArguments) {
        SpringApplication.run(CrmPlatformApplication.class, commandLineArguments);
    }
}
