package com.cobre.notifications.api.infrastructure.adapter.in.rest;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

/** Supplies an in-memory MeterRegistry for @WebMvcTest slices (no CloudWatch export in tests). */
@TestConfiguration
public class MetricsTestConfig {

    @Bean
    public MeterRegistry meterRegistry() {
        return new SimpleMeterRegistry();
    }
}
