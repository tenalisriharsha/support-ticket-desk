package com.supportdesk.backend.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * A single injectable Clock bean used everywhere the app needs "now", instead of
 * calling Instant.now() directly. The SLA engine (business-hours countdowns,
 * pause/resume, breach detection) depends on being able to swap in a fixed or
 * offset Clock in tests to simulate the passage of time without sleeping.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
