package com.cobre.notifications.api.infrastructure.adapter.out.sqs;

import com.cobre.notifications.api.infrastructure.adapter.out.LocalStackTestBase;
import com.cobre.notifications.api.core.domain.DeliveryTask;
import com.cobre.notifications.api.core.domain.WebhookUrl;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.awspring.cloud.sqs.operations.SqsTemplate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsClient;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class SqsDeliveryTaskPublisherIT extends LocalStackTestBase {

    @Autowired
    private SqsTemplate sqsTemplate;

    @Autowired
    @Qualifier(com.cobre.notifications.api.application.config.SqsConfig.DELIVERIES_QUEUE_NAME_QUALIFIER)
    private String deliveriesQueueName;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void publishesTheReplayTaskToTheDeliveriesQueue() throws Exception {
        SqsDeliveryTaskPublisher publisher = new SqsDeliveryTaskPublisher(sqsTemplate, deliveriesQueueName);
        DeliveryTask task = new DeliveryTask(
            "client-a", "evt-1", "payment.completed", WebhookUrl.of("https://example.com/hooks"));

        publisher.publish(task);

        try (SqsClient sqsClient = SqsClient.builder()
            .endpointOverride(LOCALSTACK.getEndpointOverride(
                org.testcontainers.containers.localstack.LocalStackContainer.Service.SQS))
            .region(Region.of(LOCALSTACK.getRegion()))
            .credentialsProvider(StaticCredentialsProvider.create(
                AwsBasicCredentials.create(LOCALSTACK.getAccessKey(), LOCALSTACK.getSecretKey())))
            .build()) {
            String queueUrl = sqsClient.getQueueUrl(b -> b.queueName(DELIVERIES_QUEUE)).queueUrl();
            List<String> bodies = deliveriesQueueMessages(sqsClient, queueUrl);

            assertThat(bodies).hasSize(1);
            // The app context's ObjectMapper applies the global SNAKE_CASE naming strategy
            // (see application.yml), so the wire format uses snake_case keys.
            Map<?, ?> body = objectMapper.readValue(bodies.get(0), Map.class);
            assertThat(body.get("notification_event_id")).isEqualTo("evt-1");
            assertThat(body.get("webhook_url")).isEqualTo("https://example.com/hooks");
        }
    }
}
