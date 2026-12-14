package com.upcraft.crm.probe.alpha;

import org.springframework.stereotype.Service;

import com.upcraft.crm.probe.alpha.internal.AlphaInternalHelper;

/**
 * Public entry point of the alpha module. It is the only type other modules may call.
 */
@Service
public class AlphaApi {

    private final AlphaInternalHelper alphaInternalHelper = new AlphaInternalHelper();

    /**
     * Returns a greeting for the given recipient.
     *
     * @param recipientName who is greeted
     * @return the greeting text
     */
    public String greet(String recipientName) {
        return alphaInternalHelper.buildGreeting(recipientName);
    }
}
