package com.upcraft.crm.violationfixture.two;

import com.upcraft.crm.violationfixture.one.internal.OneInternal;

/**
 * Fixture type that breaks the module rule on purpose by using another module's internal package.
 */
public class TwoService {

    private final OneInternal oneInternal = new OneInternal();

    /**
     * Returns the internal object, which is the violation.
     *
     * @return the internal object of module "one"
     */
    public OneInternal getOneInternal() {
        return oneInternal;
    }
}
