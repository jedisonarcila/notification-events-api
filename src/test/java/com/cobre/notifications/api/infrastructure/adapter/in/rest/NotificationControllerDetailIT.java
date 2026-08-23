package com.cobre.notifications.api.infrastructure.adapter.in.rest;

import com.cobre.notifications.api.application.config.AppAwsProperties;
import com.cobre.notifications.api.application.config.SecurityConfig;
import com.cobre.notifications.api.core.domain.DeliveryStatus;
import com.cobre.notifications.api.core.domain.NotificationEvent;
import com.cobre.notifications.api.core.domain.WebhookUrl;
import com.cobre.notifications.api.core.domain.exception.NotFoundException;
import com.cobre.notifications.api.core.ports.in.NotificationUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
@Import({SecurityConfig.class, SecurityTestConfig.class, MetricsTestConfig.class, AppAwsProperties.class, ClientIdResolver.class})
class NotificationControllerDetailIT {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private NotificationUseCase notificationUseCase;

    private final NotificationEvent owned = new NotificationEvent(
        "client-a", "evt-1", "payment.completed", DeliveryStatus.COMPLETED,
        Instant.parse("2026-08-01T00:00:00Z"), 2, null,
        WebhookUrl.of("https://example.com/hooks"));

    @Test
    void rejectsRequestsWithoutAToken() throws Exception {
        mockMvc.perform(get("/notification-events/evt-1"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void returnsFullDetailForAnOwnedNotification() throws Exception {
        when(notificationUseCase.get("client-a", "evt-1")).thenReturn(owned);

        mockMvc.perform(get("/notification-events/evt-1").with(TestJwt.withClientId("client-a")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.notification_event_id").value("evt-1"))
            .andExpect(jsonPath("$.event_type").value("payment.completed"))
            .andExpect(jsonPath("$.delivery_status").value("COMPLETED"))
            .andExpect(jsonPath("$.attempt_count").value(2))
            .andExpect(jsonPath("$.webhook_url").value("https://example.com/hooks"));
    }

    @Test
    void returnsNotFoundForAnotherClientsNotification() throws Exception {
        when(notificationUseCase.get("client-a", "evt-of-client-b"))
            .thenThrow(new NotFoundException("Notification not found"));

        mockMvc.perform(get("/notification-events/evt-of-client-b").with(TestJwt.withClientId("client-a")))
            .andExpect(status().isNotFound());
    }

    @Test
    void returnsNotFoundForANonexistentNotification() throws Exception {
        when(notificationUseCase.get("client-a", "does-not-exist"))
            .thenThrow(new NotFoundException("Notification not found"));

        mockMvc.perform(get("/notification-events/does-not-exist").with(TestJwt.withClientId("client-a")))
            .andExpect(status().isNotFound());
    }
}
