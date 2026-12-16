package com.fixture.modularity.beta;

import com.fixture.modularity.alpha.internal.AlphaHiddenType;

/**
 * Deliberate violation: module {@code beta} holds a type that module {@code alpha} does not expose.
 */
public class BetaUserOfHiddenType {

    private final AlphaHiddenType alphaHiddenType = new AlphaHiddenType();

    /**
     * Returns the hidden type so the compiler keeps the field in use.
     *
     * @return the hidden type of module alpha
     */
    public AlphaHiddenType getAlphaHiddenType() {
        return alphaHiddenType;
    }
}
