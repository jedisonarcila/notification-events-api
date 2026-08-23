package com.cobre.notifications.api.infrastructure.adapter.out.dynamo;

import com.cobre.notifications.api.infrastructure.adapter.out.dynamo.entity.SubscriptionItem;

import com.cobre.notifications.api.infrastructure.adapter.out.LocalStackTestBase;
import com.cobre.notifications.api.core.domain.Subscription;
import com.cobre.notifications.api.core.domain.WebhookUrl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class DynamoSubscriptionRepositoryReadIT extends LocalStackTestBase {

    @Autowired
    private DynamoDbTable<SubscriptionItem> table;

    private DynamoSubscriptionRepository repository;

    private static final String CLIENT_A = "client-read-a";
    private static final String CLIENT_B = "client-read-b";

    private Subscription subA1;
    private Subscription subA2;

    @BeforeEach
    void setUp() {
        repository = new DynamoSubscriptionRepository(table);
        subA1 = repository.create(new Subscription(
            CLIENT_A, UUID.randomUUID().toString(), "payment.completed",
            WebhookUrl.of("https://example.com/hooks"), true));
        subA2 = repository.create(new Subscription(
            CLIENT_A, UUID.randomUUID().toString(), "invoice.created",
            WebhookUrl.of("https://example.com/invoices"), true));
        repository.create(new Subscription(
            CLIENT_B, UUID.randomUUID().toString(), "payment.completed",
            WebhookUrl.of("https://example.com/other"), true));
    }

    @Test
    void listsOnlyTheRequestingClientsSubscriptionsAcrossEventTypes() {
        assertThat(repository.listByClient(CLIENT_A))
            .extracting(Subscription::subscriptionId)
            .containsExactlyInAnyOrder(subA1.subscriptionId(), subA2.subscriptionId());
    }

    @Test
    void findsASubscriptionOwnedByTheClient() {
        Optional<Subscription> found = repository.findById(CLIENT_A, subA1.subscriptionId());

        assertThat(found).contains(subA1);
    }

    @Test
    void doesNotFindASubscriptionOwnedByAnotherClient() {
        List<Subscription> clientBSubs = repository.listByClient(CLIENT_B);
        String otherClientsSubscriptionId = clientBSubs.get(0).subscriptionId();

        Optional<Subscription> found = repository.findById(CLIENT_A, otherClientsSubscriptionId);

        assertThat(found).isEmpty();
    }
}
