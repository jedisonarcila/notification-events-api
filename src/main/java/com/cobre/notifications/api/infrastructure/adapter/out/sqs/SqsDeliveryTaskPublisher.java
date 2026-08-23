package com.cobre.notifications.api.infrastructure.adapter.out.sqs;

import com.cobre.notifications.api.application.config.SqsConfig;
import com.cobre.notifications.api.core.domain.DeliveryTask;
import com.cobre.notifications.api.core.ports.out.DeliveryTaskPublisher;
import io.awspring.cloud.sqs.operations.SqsTemplate;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/**
 * Publishes a replay task to the {@code deliveries} queue. This is the ONLY queue interaction
 * this API performs — it never consumes from {@code deliveries} (that remains exclusively
 * notification-events-delivery's job).
 */
@Component
public class SqsDeliveryTaskPublisher implements DeliveryTaskPublisher {

    private final SqsTemplate sqsTemplate;
    private final String deliveriesQueueName;

    public SqsDeliveryTaskPublisher(
        SqsTemplate sqsTemplate,
        @Qualifier(SqsConfig.DELIVERIES_QUEUE_NAME_QUALIFIER) String deliveriesQueueName) {
        this.sqsTemplate = sqsTemplate;
        this.deliveriesQueueName = deliveriesQueueName;
    }

    @Override
    public void publish(DeliveryTask task) {
        sqsTemplate.send(to -> to.queue(deliveriesQueueName)
            .payload(new DeliveryTaskMessage(
                task.clientId(),
                task.notificationEventId(),
                task.eventType(),
                task.webhookUrl().value())));
    }
}
