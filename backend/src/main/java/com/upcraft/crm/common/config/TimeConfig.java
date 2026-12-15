package com.upcraft.crm.common.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides the clock used for every "now" in the application, so tests can replace it and time
 * is always UTC.
 */
@Configuration
public class TimeConfig {

    /**
     * Creates the application clock.
     *
     * @return a UTC system clock
     */
    @Bean
    public Clock applicationClock() {
        return Clock.systemUTC();
    }
}
