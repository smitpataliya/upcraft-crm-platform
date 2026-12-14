package com.upcraft.crm.probe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.Violations;

import com.upcraft.crm.violationfixture.ViolationFixtureApplication;

/**
 * S1 / AC-15: Spring Modulith must run on Spring Boot 4.0.10, detect the modules, accept clean
 * dependencies, and reject a module that reaches into another module's internals.
 */
class ModulithVerificationTest {

    // The probe has clean module boundaries, so verification passes and all modules are detected.
    @Test
    void verify_whenModulesOnlyUsePublicApis_passesAndDetectsModules() {
        ApplicationModules applicationModules = ApplicationModules.of(ProbeApplication.class);

        applicationModules.verify();

        List<String> moduleNames = applicationModules.stream()
                .map(applicationModule -> applicationModule.getIdentifier().toString())
                .toList();
        assertThat(moduleNames).contains("alpha", "beta", "web", "jobs");
    }

    // Negative control: a module that uses another module's internal package must be rejected, and
    // the violation must name the internal class (so the test cannot pass for an unrelated error).
    // Modulith skips test classes by default, so the fixture in the test folder is included explicitly.
    @Test
    void verify_whenModuleUsesAnotherModulesInternals_throwsViolationsNamingTheInternalClass() {
        ApplicationModules applicationModules =
                ApplicationModules.of(ViolationFixtureApplication.class, classLocation -> true);

        assertThatThrownBy(applicationModules::verify)
                .isInstanceOf(Violations.class)
                .hasMessageContaining("OneInternal");
    }
}
