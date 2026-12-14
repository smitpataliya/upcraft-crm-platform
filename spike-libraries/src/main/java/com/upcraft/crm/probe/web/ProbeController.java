package com.upcraft.crm.probe.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.upcraft.crm.probe.beta.BetaService;

/**
 * Probe endpoint. Deviation for the probe: it returns a plain DTO and not the project's response
 * wrapper, because only springdoc's ability to describe an endpoint is being checked.
 */
@RestController
@RequestMapping("/api/v1/probe")
public class ProbeController {

    private final BetaService betaService;

    /**
     * Creates the controller.
     *
     * @param betaService service that builds the message
     */
    public ProbeController(BetaService betaService) {
        this.betaService = betaService;
    }

    /**
     * Returns the probe message.
     *
     * @return the message wrapped in a DTO
     */
    @GetMapping
    public ProbeResponseDTO getProbeMessage() {
        return new ProbeResponseDTO(betaService.buildProbeMessage());
    }
}
