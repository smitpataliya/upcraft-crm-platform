package com.upcraft.crm.probe.beta;

import org.springframework.stereotype.Service;

import com.upcraft.crm.probe.alpha.AlphaApi;

/**
 * Beta module service. Depends only on the public API of the alpha module, as the module rules require.
 */
@Service
public class BetaService {

    private final AlphaApi alphaApi;

    /**
     * Creates the service.
     *
     * @param alphaApi public API of the alpha module
     */
    public BetaService(AlphaApi alphaApi) {
        this.alphaApi = alphaApi;
    }

    /**
     * Builds the text shown by the probe endpoint.
     *
     * @return the text produced through the alpha module
     */
    public String buildProbeMessage() {
        return alphaApi.greet("probe");
    }
}
