package com.cobre.notifications.api.application.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Exposes the configurable {@code deliveries} queue name/URL for the replay publisher. The
 * underlying SQS client/template is auto-configured by the Spring Cloud AWS SQS starter — this
 * API only ever publishes to this queue, never consumes from it.
 */
@Configuration
public class SqsConfig {

    public static final String DELIVERIES_QUEUE_NAME_QUALIFIER = "deliveriesQueueName";

    @Bean(DELIVERIES_QUEUE_NAME_QUALIFIER)
    public String deliveriesQueueName(AppAwsProperties properties) {
        return properties.getQueues().getDeliveriesUrl();
    }
}
