package com.cobre.notifications.api.infrastructure.adapter.out.dynamo;

import com.cobre.notifications.api.infrastructure.adapter.out.dynamo.entity.SubscriptionItem;

import com.cobre.notifications.api.infrastructure.adapter.out.LocalStackTestBase;
import com.cobre.notifications.api.core.domain.Subscription;
import com.cobre.notifications.api.core.domain.WebhookUrl;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class DynamoSubscriptionRepositoryCreateIT extends LocalStackTestBase {

    @Autowired
    private DynamoDbTable<SubscriptionItem> table;

    private DynamoSubscriptionRepository repository;

    private static final String CLIENT = "client-create-a";

    @Test
    void createsAndPersistsASubscription() {
        repository = new DynamoSubscriptionRepository(table);
        Subscription subscription = new Subscription(
            CLIENT, UUID.randomUUID().toString(), "payment.completed",
            WebhookUrl.of("https://example.com/hooks"), true);

        Subscription result = repository.create(subscription);

        assertThat(result).isEqualTo(subscription);
        assertThat(repository.findById(CLIENT, subscription.subscriptionId())).contains(subscription);
    }

    @Test
    void detectsAnExistingActiveDuplicateByEventTypeAndWebhookUrl() {
        repository = new DynamoSubscriptionRepository(table);
        Subscription subscription = new Subscription(
            CLIENT, UUID.randomUUID().toString(), "invoice.created",
            WebhookUrl.of("https://example.com/invoices"), true);
        repository.create(subscription);

        boolean exists = repository.existsActiveByEventTypeAndWebhookUrl(
            CLIENT, "invoice.created", "https://example.com/invoices");
        boolean differentUrlExists = repository.existsActiveByEventTypeAndWebhookUrl(
            CLIENT, "invoice.created", "https://example.com/other");

        assertThat(exists).isTrue();
        assertThat(differentUrlExists).isFalse();
    }

    @Test
    void doesNotCountADeactivatedSubscriptionAsAnActiveDuplicate() {
        repository = new DynamoSubscriptionRepository(table);
        Subscription subscription = new Subscription(
            CLIENT, UUID.randomUUID().toString(), "invoice.paid",
            WebhookUrl.of("https://example.com/paid"), true);
        repository.create(subscription);
        repository.update(subscription.deactivated());

        boolean exists = repository.existsActiveByEventTypeAndWebhookUrl(
            CLIENT, "invoice.paid", "https://example.com/paid");

        assertThat(exists).isFalse();
    }
}
