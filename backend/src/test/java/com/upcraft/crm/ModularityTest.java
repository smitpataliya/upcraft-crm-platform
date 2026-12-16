package com.upcraft.crm;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.core.Violations;

import com.fixture.modularity.FixtureApplication;

/**
 * Guards the modular-monolith boundaries of ADR-0001 (Phase 0 acceptance AC-15).
 *
 * <p>The tests need no Spring context, database or Docker: they read the compiled classes and fail the build
 * when a class of one module uses a type that another module does not expose, or a module that is not on its
 * allowed list. Two negative controls run the same check on a tiny fixture application that breaks both rules on
 * purpose, so a green result of the real check cannot come from a check that never fails.
 */
class ModularityTest {

    /**
     * Verifies that no module reaches into the internals of another module, that no module uses a module outside
     * its allowed list, and that module dependencies have no cycle. A failure message lists every offending class
     * and the type it should not use.
     */
    @Test
    void applicationModules_whenVerified_haveNoBoundaryViolations() {
        ApplicationModules applicationModules = ApplicationModules.of(CrmPlatformApplication.class);

        applicationModules.verify();
    }

    /**
     * Negative control: a module that holds a type from a sub-package of another module must be reported, with the
     * name of the hidden type.
     */
    @Test
    void verify_whenModuleUsesHiddenTypeOfAnotherModule_reportsTheHiddenType() {
        ApplicationModules fixtureModules = loadFixtureModules();

        assertThatThrownBy(() -> fixtureModules.detectViolations().throwIfPresent())
                .isInstanceOf(Violations.class)
                .hasMessageContaining("Module 'beta' depends on non-exposed type")
                .hasMessageContaining("AlphaHiddenType");
    }

    /**
     * Negative control: a module that uses an exposed type of a module that is not on its allowed list must be
     * reported, with the module's allowed targets.
     */
    @Test
    void verify_whenModuleUsesModuleOutsideItsAllowedList_reportsTheAllowedTargets() {
        ApplicationModules fixtureModules = loadFixtureModules();

        assertThatThrownBy(() -> fixtureModules.detectViolations().throwIfPresent())
                .isInstanceOf(Violations.class)
                .hasMessageContaining("Module 'gamma' depends on module 'beta'")
                .hasMessageContaining("Allowed targets: alpha");
    }

    /**
     * Reads the fixture application's modules. Modulith skips test classes by default, and the fixture lives in the
     * test tree on purpose (it must never ship), so this import option keeps every class.
     *
     * @return the modules of the fixture application
     */
    private ApplicationModules loadFixtureModules() {
        return ApplicationModules.of(FixtureApplication.class, location -> true);
    }
}
