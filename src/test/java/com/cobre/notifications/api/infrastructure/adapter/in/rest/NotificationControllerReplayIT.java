package com.cobre.notifications.api.infrastructure.adapter.in.rest;

import com.cobre.notifications.api.application.config.AppAwsProperties;
import com.cobre.notifications.api.application.config.SecurityConfig;
import com.cobre.notifications.api.core.domain.DeliveryStatus;
import com.cobre.notifications.api.core.domain.NotificationEvent;
import com.cobre.notifications.api.core.domain.WebhookUrl;
import com.cobre.notifications.api.core.domain.exception.ConflictException;
import com.cobre.notifications.api.core.domain.exception.NotFoundException;
import com.cobre.notifications.api.core.ports.in.NotificationUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
@Import({SecurityConfig.class, SecurityTestConfig.class, MetricsTestConfig.class, AppAwsProperties.class, ClientIdResolver.class})
class NotificationControllerReplayIT {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private NotificationUseCase notificationUseCase;

    @Test
    void rejectsRequestsWithoutAToken() throws Exception {
        mockMvc.perform(post("/notification-events/evt-1/replay"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void acceptsAReplayOfAFailedNotification() throws Exception {
        NotificationEvent replayed = new NotificationEvent(
            "client-a", "evt-1", "payment.completed", DeliveryStatus.FAILED,
            Instant.parse("2026-08-01T00:00:00Z"), 3, "timeout",
            WebhookUrl.of("https://example.com/hooks"));
        when(notificationUseCase.replay("client-a", "evt-1")).thenReturn(replayed);

        mockMvc.perform(post("/notification-events/evt-1/replay").with(TestJwt.withClientId("client-a")))
            .andExpect(status().isAccepted())
            .andExpect(jsonPath("$.notification_event_id").value("evt-1"))
            .andExpect(jsonPath("$.status").value("REPLAY_ACCEPTED"));
    }

    @Test
    void rejectsAReplayOfACompletedNotificationWithConflict() throws Exception {
        doThrow(new ConflictException("Only a FAILED notification can be replayed"))
            .when(notificationUseCase).replay("client-a", "evt-completed");

        mockMvc.perform(post("/notification-events/evt-completed/replay").with(TestJwt.withClientId("client-a")))
            .andExpect(status().isConflict());
    }

    @Test
    void returnsNotFoundForAMissingOrOtherClientsNotification() throws Exception {
        doThrow(new NotFoundException("Notification not found"))
            .when(notificationUseCase).replay("client-a", "does-not-exist");

        mockMvc.perform(post("/notification-events/does-not-exist/replay").with(TestJwt.withClientId("client-a")))
            .andExpect(status().isNotFound());
    }
}
