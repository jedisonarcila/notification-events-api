package com.cobre.notifications.api.infrastructure.adapter.out.dynamo.entity;

import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbAttribute;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbBean;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondaryPartitionKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSecondarySortKey;
import software.amazon.awssdk.enhanced.dynamodb.mapper.annotations.DynamoDbSortKey;

/**
 * DynamoDB item shape for table {@code notification_events} (read model, created and written by
 * notification-events-delivery; this API only reads it). PK = client_id, SK =
 * delivery_date#notification_event_id. GSI {@code gsi-status}: PK = client_id#delivery_status,
 * SK = delivery_date.
 */
@DynamoDbBean
public class NotificationEventItem {

    private String clientId;
    private String sk;
    private String clientIdStatus;
    private String notificationEventId;
    private String eventType;
    private String deliveryStatus;
    private String deliveryDate;
    private Integer attemptCount;
    private String lastError;
    private String webhookUrl;
    private Long ttl;

    @DynamoDbPartitionKey
    @DynamoDbAttribute("client_id")
    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    @DynamoDbSortKey
    @DynamoDbAttribute("sk")
    public String getSk() {
        return sk;
    }

    public void setSk(String sk) {
        this.sk = sk;
    }

    @DynamoDbSecondaryPartitionKey(indexNames = "gsi-status")
    @DynamoDbAttribute("client_id_status")
    public String getClientIdStatus() {
        return clientIdStatus;
    }

    public void setClientIdStatus(String clientIdStatus) {
        this.clientIdStatus = clientIdStatus;
    }

    @DynamoDbSecondarySortKey(indexNames = "gsi-status")
    @DynamoDbAttribute("delivery_date")
    public String getDeliveryDate() {
        return deliveryDate;
    }

    public void setDeliveryDate(String deliveryDate) {
        this.deliveryDate = deliveryDate;
    }

    @DynamoDbAttribute("notification_event_id")
    public String getNotificationEventId() {
        return notificationEventId;
    }

    public void setNotificationEventId(String notificationEventId) {
        this.notificationEventId = notificationEventId;
    }

    @DynamoDbAttribute("event_type")
    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    @DynamoDbAttribute("delivery_status")
    public String getDeliveryStatus() {
        return deliveryStatus;
    }

    public void setDeliveryStatus(String deliveryStatus) {
        this.deliveryStatus = deliveryStatus;
    }

    @DynamoDbAttribute("attempt_count")
    public Integer getAttemptCount() {
        return attemptCount;
    }

    public void setAttemptCount(Integer attemptCount) {
        this.attemptCount = attemptCount;
    }

    @DynamoDbAttribute("last_error")
    public String getLastError() {
        return lastError;
    }

    public void setLastError(String lastError) {
        this.lastError = lastError;
    }

    @DynamoDbAttribute("webhook_url")
    public String getWebhookUrl() {
        return webhookUrl;
    }

    public void setWebhookUrl(String webhookUrl) {
        this.webhookUrl = webhookUrl;
    }

    @DynamoDbAttribute("ttl")
    public Long getTtl() {
        return ttl;
    }

    public void setTtl(Long ttl) {
        this.ttl = ttl;
    }

    public static String buildSk(String deliveryDateIso, String notificationEventId) {
        return deliveryDateIso + "#" + notificationEventId;
    }

    public static String buildClientIdStatus(String clientId, String deliveryStatus) {
        return clientId + "#" + deliveryStatus;
    }
}
