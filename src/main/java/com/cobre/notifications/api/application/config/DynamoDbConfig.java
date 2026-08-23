package com.cobre.notifications.api.application.config;

import com.cobre.notifications.api.infrastructure.adapter.out.dynamo.entity.NotificationEventItem;
import com.cobre.notifications.api.infrastructure.adapter.out.dynamo.entity.SubscriptionItem;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbEnhancedClient;
import software.amazon.awssdk.enhanced.dynamodb.DynamoDbTable;
import software.amazon.awssdk.enhanced.dynamodb.TableSchema;

/**
 * Exposes ready-to-use {@link DynamoDbTable} beans for both tables, bound to the configurable
 * table names in {@link AppAwsProperties}. The underlying {@link DynamoDbEnhancedClient} bean is
 * auto-configured by the Spring Cloud AWS DynamoDB starter.
 */
@Configuration
@EnableConfigurationProperties(AppAwsProperties.class)
public class DynamoDbConfig {

    @Bean
    public DynamoDbTable<NotificationEventItem> notificationEventTable(
        DynamoDbEnhancedClient enhancedClient, AppAwsProperties properties) {
        return enhancedClient.table(
            properties.getTables().getNotificationEvents(),
            TableSchema.fromBean(NotificationEventItem.class));
    }

    @Bean
    public DynamoDbTable<SubscriptionItem> subscriptionTable(
        DynamoDbEnhancedClient enhancedClient, AppAwsProperties properties) {
        return enhancedClient.table(
            properties.getTables().getSubscriptions(),
            TableSchema.fromBean(SubscriptionItem.class));
    }
}
