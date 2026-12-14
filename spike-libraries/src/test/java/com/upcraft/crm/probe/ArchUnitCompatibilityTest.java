package com.upcraft.crm.probe;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;

/**
 * S1: ArchUnit must read Java 21 class files built for Spring Boot 4.0.10, pass a true rule and
 * fail a false one.
 */
class ArchUnitCompatibilityTest {

    private static final String PROBE_PACKAGE = "com.upcraft.crm.probe";

    // True rule: alpha does not depend on beta.
    @Test
    void rule_whenAlphaDoesNotUseBeta_passes() {
        JavaClasses probeClasses = new ClassFileImporter().importPackages(PROBE_PACKAGE);

        noClasses().that().resideInAPackage("..alpha..")
                .should().dependOnClassesThat().resideInAPackage("..beta..")
                .check(probeClasses);
    }

    // Negative control: beta does use alpha, so the opposite rule must fail.
    @Test
    void rule_whenBetaUsesAlphaButRuleForbidsIt_fails() {
        JavaClasses probeClasses = new ClassFileImporter().importPackages(PROBE_PACKAGE);

        assertThatThrownBy(() -> noClasses().that().resideInAPackage("..beta..")
                .should().dependOnClassesThat().resideInAPackage("..alpha..")
                .check(probeClasses))
                .isInstanceOf(AssertionError.class);
    }
}
