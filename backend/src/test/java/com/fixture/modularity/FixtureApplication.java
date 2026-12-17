package com.fixture.modularity;

import org.springframework.modulith.Modulithic;

/**
 * Root marker of a tiny fixture application used only by {@code ModularityTest}. It sits outside
 * {@code com.upcraft.crm}, so the real boundary check never scans it. It holds two deliberate violations:
 * module {@code beta} uses a hidden type of {@code alpha}, and module {@code gamma} uses {@code beta}
 * although it may depend only on {@code alpha}.
 */
@Modulithic
public final class FixtureApplication {

    private FixtureApplication() {
    }
}
