package com.cobre.notifications.api.application.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Binds the {@code app.*} configuration tree — table names, queue URL, pagination defaults. */
@ConfigurationProperties(prefix = "app")
public class AppAwsProperties {

    private final Tables tables = new Tables();
    private final Queues queues = new Queues();
    private final Pagination pagination = new Pagination();

    public Tables getTables() {
        return tables;
    }

    public Queues getQueues() {
        return queues;
    }

    public Pagination getPagination() {
        return pagination;
    }

    public static class Tables {
        private String notificationEvents;
        private String subscriptions;

        public String getNotificationEvents() {
            return notificationEvents;
        }

        public void setNotificationEvents(String notificationEvents) {
            this.notificationEvents = notificationEvents;
        }

        public String getSubscriptions() {
            return subscriptions;
        }

        public void setSubscriptions(String subscriptions) {
            this.subscriptions = subscriptions;
        }
    }

    public static class Queues {
        private String deliveriesUrl;

        public String getDeliveriesUrl() {
            return deliveriesUrl;
        }

        public void setDeliveriesUrl(String deliveriesUrl) {
            this.deliveriesUrl = deliveriesUrl;
        }
    }

    public static class Pagination {
        private int defaultLimit = 50;
        private int maxLimit = 100;

        public int getDefaultLimit() {
            return defaultLimit;
        }

        public void setDefaultLimit(int defaultLimit) {
            this.defaultLimit = defaultLimit;
        }

        public int getMaxLimit() {
            return maxLimit;
        }

        public void setMaxLimit(int maxLimit) {
            this.maxLimit = maxLimit;
        }
    }
}
