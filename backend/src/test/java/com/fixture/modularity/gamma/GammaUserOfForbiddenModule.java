package com.fixture.modularity.gamma;

import com.fixture.modularity.beta.BetaUserOfHiddenType;

/**
 * Deliberate violation: module {@code gamma} may depend only on {@code alpha}, but it uses a public type of
 * module {@code beta}.
 */
public class GammaUserOfForbiddenModule {

    private final BetaUserOfHiddenType betaUserOfHiddenType = new BetaUserOfHiddenType();

    /**
     * Returns the forbidden dependency so the compiler keeps the field in use.
     *
     * @return the type of module beta
     */
    public BetaUserOfHiddenType getBetaUserOfHiddenType() {
        return betaUserOfHiddenType;
    }
}
