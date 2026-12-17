package com.upcraft.crm;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Profiles;

/**
 * Entry point of the CRM platform backend. A modular monolith: each business area is a top-level
 * package under this one (see docs/03-architecture.md, section 12, and ADR-0001).
 */
@SpringBootApplication
public class CrmPlatformApplication {

    /**
     * Name of the profile of the one-shot provisioning command (ADR-0011). It must match the profile of
     * {@code ProvisioningCommandRunner}.
     */
    private static final String PROVISION_PROFILE = "provision";

    /**
     * Starts the application. A one-shot command (the {@code provision} profile) ends the process itself once
     * it has finished, with the exit code Spring Boot works out, so a stray non-daemon thread can never keep
     * it alive. A refusal makes {@code SpringApplication.run} throw, which closes the context and ends the
     * process with a non-zero code.
     *
     * @param commandLineArguments the arguments given on the command line
     */
    public static void main(String[] commandLineArguments) {
        ConfigurableApplicationContext applicationContext =
                SpringApplication.run(CrmPlatformApplication.class, commandLineArguments);
        if (applicationContext.getEnvironment().acceptsProfiles(Profiles.of(PROVISION_PROFILE))) {
            System.exit(SpringApplication.exit(applicationContext));
        }
    }
}
