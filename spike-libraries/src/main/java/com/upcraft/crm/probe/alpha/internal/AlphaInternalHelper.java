package com.upcraft.crm.probe.alpha.internal;

/**
 * Internal detail of the alpha module. Other modules must not use it; Spring Modulith should
 * treat this package as private to alpha.
 */
public class AlphaInternalHelper {

    /**
     * Builds the greeting text for the alpha module.
     *
     * @param recipientName who is greeted
     * @return the greeting
     */
    public String buildGreeting(String recipientName) {
        return String.format("Hello %s from alpha", recipientName);
    }
}
