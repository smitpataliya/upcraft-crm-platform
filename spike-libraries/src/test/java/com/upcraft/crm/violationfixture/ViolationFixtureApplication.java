package com.upcraft.crm.violationfixture;

import org.springframework.modulith.Modulithic;

/**
 * Base class of a deliberately broken fixture used only as a negative control for the Spring
 * Modulith check. It is outside the probe's component scan, so it never starts as an application.
 * Modulith needs this root annotation to treat the package as a modular application.
 */
@Modulithic
public class ViolationFixtureApplication {
}
