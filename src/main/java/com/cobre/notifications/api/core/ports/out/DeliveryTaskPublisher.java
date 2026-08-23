package com.cobre.notifications.api.core.ports.out;

import com.cobre.notifications.api.core.domain.DeliveryTask;

/**
 * Output port for re-injecting a replay into the delivery flow. This is the ONLY queue
 * interaction this API performs — it publishes, it never consumes (that boundary belongs
 * exclusively to notification-events-delivery).
 */
public interface DeliveryTaskPublisher {

    void publish(DeliveryTask task);
}
