package com.cobre.notifications.api.infrastructure.adapter.in.rest;

import com.cobre.notifications.api.application.config.SecurityConfig;
import com.cobre.notifications.api.core.domain.Subscription;
import com.cobre.notifications.api.core.domain.WebhookUrl;
import com.cobre.notifications.api.core.domain.exception.InvalidRequestException;
import com.cobre.notifications.api.core.domain.exception.NotFoundException;
import com.cobre.notifications.api.core.ports.in.SubscriptionUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SubscriptionController.class)
@Import({SecurityConfig.class, SecurityTestConfig.class, MetricsTestConfig.class, ClientIdResolver.class})
class SubscriptionControllerWriteIT {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private SubscriptionUseCase subscriptionUseCase;

    private final Subscription updated = new Subscription(
        "client-a", "sub-1", "payment.completed", WebhookUrl.of("https://example.org/hooks"), true);

    @Test
    void updatesTheWebhookUrlOfAnOwnedSubscription() throws Exception {
        when(subscriptionUseCase.update("client-a", "sub-1", "https://example.org/hooks"))
            .thenReturn(updated);

        mockMvc.perform(put("/subscriptions/sub-1")
                .with(TestJwt.withClientId("client-a"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"webhook_url\":\"https://example.org/hooks\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.webhook_url").value("https://example.org/hooks"));
    }

    @Test
    void rejectsAnUnsafeUpdateUrlWith400() throws Exception {
        when(subscriptionUseCase.update(any(), any(), any()))
            .thenThrow(new InvalidRequestException("webhook_url is not a valid destination"));

        mockMvc.perform(put("/subscriptions/sub-1")
                .with(TestJwt.withClientId("client-a"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"webhook_url\":\"http://169.254.169.254/\"}"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void returnsNotFoundWhenUpdatingAnotherClientsOrMissingSubscription() throws Exception {
        when(subscriptionUseCase.update(any(), any(), any()))
            .thenThrow(new NotFoundException("Subscription not found"));

        mockMvc.perform(put("/subscriptions/sub-of-b")
                .with(TestJwt.withClientId("client-a"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"webhook_url\":\"https://example.org/hooks\"}"))
            .andExpect(status().isNotFound());
    }

    @Test
    void deactivatesAnOwnedSubscription() throws Exception {
        doNothing().when(subscriptionUseCase).deactivate("client-a", "sub-1");

        mockMvc.perform(delete("/subscriptions/sub-1").with(TestJwt.withClientId("client-a")))
            .andExpect(status().isNoContent());
    }

    @Test
    void returnsNotFoundWhenDeactivatingAnotherClientsOrMissingSubscription() throws Exception {
        doThrow(new NotFoundException("Subscription not found"))
            .when(subscriptionUseCase).deactivate("client-a", "sub-of-b");

        mockMvc.perform(delete("/subscriptions/sub-of-b").with(TestJwt.withClientId("client-a")))
            .andExpect(status().isNotFound());
    }
}
