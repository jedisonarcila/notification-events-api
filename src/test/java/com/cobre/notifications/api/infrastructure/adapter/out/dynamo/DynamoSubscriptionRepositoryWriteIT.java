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
class DynamoSubscriptionRepositoryWriteIT extends LocalStackTestBase {

    @Autowired
    private DynamoDbTable<SubscriptionItem> table;

    private DynamoSubscriptionRepository repository;

    private static final String CLIENT = "client-write-a";

    @Test
    void updatesTheWebhookUrlAndPersistsIt() {
        repository = new DynamoSubscriptionRepository(table);
        Subscription original = repository.create(new Subscription(
            CLIENT, UUID.randomUUID().toString(), "payment.completed",
            WebhookUrl.of("https://example.com/hooks"), true));

        Subscription updated = repository.update(original.withWebhookUrl(WebhookUrl.of("https://example.org/hooks")));

        assertThat(updated.webhookUrl().value()).isEqualTo("https://example.org/hooks");
        assertThat(repository.findById(CLIENT, original.subscriptionId()))
            .contains(updated);
    }

    @Test
    void deactivatingPreservesTheRowInsteadOfDeletingIt() {
        repository = new DynamoSubscriptionRepository(table);
        Subscription original = repository.create(new Subscription(
            CLIENT, UUID.randomUUID().toString(), "invoice.created",
            WebhookUrl.of("https://example.com/invoices"), true));

        repository.update(original.deactivated());

        var found = repository.findById(CLIENT, original.subscriptionId());
        assertThat(found).isPresent();
        assertThat(found.get().active()).isFalse();
    }
}
