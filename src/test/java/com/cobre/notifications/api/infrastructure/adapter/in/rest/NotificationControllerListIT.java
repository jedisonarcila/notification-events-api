package com.cobre.notifications.api.infrastructure.adapter.in.rest;

import com.cobre.notifications.api.application.config.AppAwsProperties;
import com.cobre.notifications.api.application.config.SecurityConfig;
import com.cobre.notifications.api.core.domain.DeliveryStatus;
import com.cobre.notifications.api.core.domain.NotificationEvent;
import com.cobre.notifications.api.core.domain.Page;
import com.cobre.notifications.api.core.domain.WebhookUrl;
import com.cobre.notifications.api.core.domain.exception.InvalidRequestException;
import com.cobre.notifications.api.core.ports.in.NotificationUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationController.class)
@Import({SecurityConfig.class, SecurityTestConfig.class, MetricsTestConfig.class, AppAwsProperties.class, ClientIdResolver.class})
class NotificationControllerListIT {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private NotificationUseCase notificationUseCase;

    private final NotificationEvent sample = new NotificationEvent(
        "client-a", "evt-1", "payment.completed", DeliveryStatus.FAILED,
        Instant.parse("2026-08-01T00:00:00Z"), 3, "timeout",
        WebhookUrl.of("https://example.com/hooks"));

    @Test
    void rejectsRequestsWithoutAToken() throws Exception {
        mockMvc.perform(get("/notification-events"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void returnsAnEmptyListWhenNothingMatches() throws Exception {
        when(notificationUseCase.list(any(), any(), any())).thenReturn(Page.of(List.of(), null));

        mockMvc.perform(get("/notification-events").with(TestJwt.withClientId("client-a")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items").isEmpty())
            .andExpect(jsonPath("$.next_cursor").doesNotExist());
    }

    @Test
    void returnsMatchingNotificationsWithFilters() throws Exception {
        when(notificationUseCase.list(any(), any(), any()))
            .thenReturn(Page.of(List.of(sample), "opaque-cursor"));

        mockMvc.perform(get("/notification-events")
                .param("status", "FAILED")
                .with(TestJwt.withClientId("client-a")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items[0].notification_event_id").value("evt-1"))
            .andExpect(jsonPath("$.items[0].delivery_status").value("FAILED"))
            .andExpect(jsonPath("$.next_cursor").value("opaque-cursor"));
    }

    @Test
    void translatesAnInvalidRequestExceptionFromTheUseCaseInto400() throws Exception {
        // The real NotificationUseCaseImpl rejects an inverted range itself (see
        // NotificationUseCaseTest); here we verify the controller/GlobalExceptionHandler
        // wiring correctly turns that into a 400 response.
        when(notificationUseCase.list(any(), any(), any()))
            .thenThrow(new InvalidRequestException("'from' must not be after 'to'"));

        mockMvc.perform(get("/notification-events")
                .param("from", "2026-08-10T00:00:00Z")
                .param("to", "2026-08-01T00:00:00Z")
                .with(TestJwt.withClientId("client-a")))
            .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsAMalformedCursorPropagatedAsInvalidRequest() throws Exception {
        when(notificationUseCase.list(any(), any(), any()))
            .thenThrow(new InvalidRequestException("cursor is malformed"));

        mockMvc.perform(get("/notification-events")
                .param("cursor", "not-a-valid-cursor")
                .with(TestJwt.withClientId("client-a")))
            .andExpect(status().isBadRequest());
    }
}
