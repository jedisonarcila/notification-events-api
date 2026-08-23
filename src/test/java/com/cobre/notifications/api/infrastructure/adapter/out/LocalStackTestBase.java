package com.cobre.notifications.api.infrastructure.adapter.out;

import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.localstack.LocalStackContainer;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeDefinition;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.GlobalSecondaryIndex;
import software.amazon.awssdk.services.dynamodb.model.KeySchemaElement;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.Projection;
import software.amazon.awssdk.services.dynamodb.model.ProjectionType;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;
import software.amazon.awssdk.services.sqs.SqsClient;

import java.time.Duration;
import java.util.List;

/**
 * Shared LocalStack container (DynamoDB + SQS) for adapter integration tests. The container is a
 * process-wide singleton (started once in a static initializer, never explicitly stopped —
 * Testcontainers' Ryuk reaper cleans it up when the JVM exits) so multiple test classes don't each
 * pay container-startup cost. Provisions both tables (with the {@code gsi-status} GSI) and the
 * {@code deliveries} queue, mirroring the production schema in data-model.md.
 */
@Testcontainers
@ActiveProfiles("test")
public abstract class LocalStackTestBase {

    protected static final String NOTIFICATION_EVENTS_TABLE = "notification_events";
    protected static final String SUBSCRIPTIONS_TABLE = "subscriptions";
    protected static final String DELIVERIES_QUEUE = "deliveries";

    protected static final LocalStackContainer LOCALSTACK =
        new LocalStackContainer(DockerImageName.parse("localstack/localstack:3.7"))
            .withServices(LocalStackContainer.Service.DYNAMODB, LocalStackContainer.Service.SQS)
            .withStartupTimeout(Duration.ofMinutes(2));

    static {
        LOCALSTACK.start();
        bootstrapResources();
    }

    @DynamicPropertySource
    static void awsProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.cloud.aws.region.static", () -> LOCALSTACK.getRegion());
        registry.add("spring.cloud.aws.credentials.access-key", () -> LOCALSTACK.getAccessKey());
        registry.add("spring.cloud.aws.credentials.secret-key", () -> LOCALSTACK.getSecretKey());
        registry.add("spring.cloud.aws.dynamodb.endpoint",
            () -> LOCALSTACK.getEndpointOverride(LocalStackContainer.Service.DYNAMODB).toString());
        registry.add("spring.cloud.aws.sqs.endpoint",
            () -> LOCALSTACK.getEndpointOverride(LocalStackContainer.Service.SQS).toString());
    }

    private static void bootstrapResources() {
        try (DynamoDbClient dynamoDbClient = DynamoDbClient.builder()
            .endpointOverride(LOCALSTACK.getEndpointOverride(LocalStackContainer.Service.DYNAMODB))
            .region(Region.of(LOCALSTACK.getRegion()))
            .credentialsProvider(StaticCredentialsProvider.create(
                AwsBasicCredentials.create(LOCALSTACK.getAccessKey(), LOCALSTACK.getSecretKey())))
            .build()) {

            dynamoDbClient.createTable(builder -> builder
                .tableName(NOTIFICATION_EVENTS_TABLE)
                .billingMode(BillingMode.PAY_PER_REQUEST)
                .keySchema(
                    KeySchemaElement.builder().attributeName("client_id").keyType(KeyType.HASH).build(),
                    KeySchemaElement.builder().attributeName("sk").keyType(KeyType.RANGE).build())
                .attributeDefinitions(
                    AttributeDefinition.builder().attributeName("client_id").attributeType(ScalarAttributeType.S).build(),
                    AttributeDefinition.builder().attributeName("sk").attributeType(ScalarAttributeType.S).build(),
                    AttributeDefinition.builder().attributeName("client_id_status").attributeType(ScalarAttributeType.S).build(),
                    AttributeDefinition.builder().attributeName("delivery_date").attributeType(ScalarAttributeType.S).build())
                .globalSecondaryIndexes(GlobalSecondaryIndex.builder()
                    .indexName("gsi-status")
                    .keySchema(
                        KeySchemaElement.builder().attributeName("client_id_status").keyType(KeyType.HASH).build(),
                        KeySchemaElement.builder().attributeName("delivery_date").keyType(KeyType.RANGE).build())
                    .projection(Projection.builder().projectionType(ProjectionType.ALL).build())
                    .build()));
            dynamoDbClient.waiter().waitUntilTableExists(builder -> builder.tableName(NOTIFICATION_EVENTS_TABLE));

            dynamoDbClient.createTable(builder -> builder
                .tableName(SUBSCRIPTIONS_TABLE)
                .billingMode(BillingMode.PAY_PER_REQUEST)
                .keySchema(
                    KeySchemaElement.builder().attributeName("client_id").keyType(KeyType.HASH).build(),
                    KeySchemaElement.builder().attributeName("sk").keyType(KeyType.RANGE).build())
                .attributeDefinitions(
                    AttributeDefinition.builder().attributeName("client_id").attributeType(ScalarAttributeType.S).build(),
                    AttributeDefinition.builder().attributeName("sk").attributeType(ScalarAttributeType.S).build()));
            dynamoDbClient.waiter().waitUntilTableExists(builder -> builder.tableName(SUBSCRIPTIONS_TABLE));
        }

        try (SqsClient sqsClient = SqsClient.builder()
            .endpointOverride(LOCALSTACK.getEndpointOverride(LocalStackContainer.Service.SQS))
            .region(Region.of(LOCALSTACK.getRegion()))
            .credentialsProvider(StaticCredentialsProvider.create(
                AwsBasicCredentials.create(LOCALSTACK.getAccessKey(), LOCALSTACK.getSecretKey())))
            .build()) {
            sqsClient.createQueue(builder -> builder.queueName(DELIVERIES_QUEUE));
        }
    }

    protected static List<String> deliveriesQueueMessages(SqsClient sqsClient, String queueUrl) {
        return sqsClient.receiveMessage(builder -> builder.queueUrl(queueUrl).maxNumberOfMessages(10))
            .messages()
            .stream()
            .map(software.amazon.awssdk.services.sqs.model.Message::body)
            .toList();
    }
}
