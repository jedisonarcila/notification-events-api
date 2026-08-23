package com.cobre.notifications.api.infrastructure.adapter.in.rest;

import com.cobre.notifications.api.application.config.SecurityConfig;
import com.cobre.notifications.api.core.domain.Subscription;
import com.cobre.notifications.api.core.domain.WebhookUrl;
import com.cobre.notifications.api.core.domain.exception.ConflictException;
import com.cobre.notifications.api.core.domain.exception.InvalidRequestException;
import com.cobre.notifications.api.core.ports.in.SubscriptionUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SubscriptionController.class)
@Import({SecurityConfig.class, SecurityTestConfig.class, MetricsTestConfig.class, ClientIdResolver.class})
class SubscriptionControllerCreateIT {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private SubscriptionUseCase subscriptionUseCase;

    private final Subscription created = new Subscription(
        "client-a", "sub-1", "payment.completed", WebhookUrl.of("https://example.com/hooks"), true);

    @Test
    void rejectsRequestsWithoutAToken() throws Exception {
        mockMvc.perform(post("/subscriptions")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"event_type\":\"payment.completed\",\"webhook_url\":\"https://example.com/hooks\"}"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void createsAnActiveSubscription() throws Exception {
        when(subscriptionUseCase.create("client-a", "payment.completed", "https://example.com/hooks"))
            .thenReturn(created);

        mockMvc.perform(post("/subscriptions")
                .with(TestJwt.withClientId("client-a"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"event_type\":\"payment.completed\",\"webhook_url\":\"https://example.com/hooks\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.subscription_id").value("sub-1"))
            .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void rejectsAnUnsafeWebhookUrlWith400() throws Exception {
        when(subscriptionUseCase.create(any(), any(), any()))
            .thenThrow(new InvalidRequestException("webhook_url is not a valid destination"));

        mockMvc.perform(post("/subscriptions")
                .with(TestJwt.withClientId("client-a"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"event_type\":\"payment.completed\",\"webhook_url\":\"http://169.254.169.254/\"}"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsAnExactDuplicateWith409() throws Exception {
        when(subscriptionUseCase.create(any(), any(), any()))
            .thenThrow(new ConflictException("An active subscription with this event_type and webhook_url already exists"));

        mockMvc.perform(post("/subscriptions")
                .with(TestJwt.withClientId("client-a"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"event_type\":\"payment.completed\",\"webhook_url\":\"https://example.com/hooks\"}"))
            .andExpect(status().isConflict());
    }
}
