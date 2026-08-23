package com.cobre.notifications.api.application.config;

import com.cobre.notifications.api.core.ports.in.NotificationUseCase;
import com.cobre.notifications.api.core.ports.in.SubscriptionUseCase;
import com.cobre.notifications.api.core.ports.out.DeliveryTaskPublisher;
import com.cobre.notifications.api.core.ports.out.NotificationRepository;
import com.cobre.notifications.api.core.ports.out.SubscriptionRepository;
import com.cobre.notifications.api.core.usecase.NotificationUseCaseImpl;
import com.cobre.notifications.api.core.usecase.SubscriptionUseCaseImpl;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires domain use cases to their adapter-provided ports. Use case implementations live in
 * {@code core.usecase} as plain Java (no Spring annotations, per constitution Principle I) —
 * this is the one place in the codebase allowed to `new` them up with their injected ports.
 */
@Configuration
public class UseCaseConfig {

    @Bean
    public NotificationUseCase notificationUseCase(
        NotificationRepository notificationRepository, DeliveryTaskPublisher deliveryTaskPublisher) {
        return new NotificationUseCaseImpl(notificationRepository, deliveryTaskPublisher);
    }

    @Bean
    public SubscriptionUseCase subscriptionUseCase(SubscriptionRepository subscriptionRepository) {
        return new SubscriptionUseCaseImpl(subscriptionRepository);
    }
}
