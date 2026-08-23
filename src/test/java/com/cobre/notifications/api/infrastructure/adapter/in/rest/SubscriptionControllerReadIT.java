package com.cobre.notifications.api.infrastructure.adapter.in.rest;

import com.cobre.notifications.api.application.config.SecurityConfig;
import com.cobre.notifications.api.core.domain.Subscription;
import com.cobre.notifications.api.core.domain.WebhookUrl;
import com.cobre.notifications.api.core.domain.exception.NotFoundException;
import com.cobre.notifications.api.core.ports.in.SubscriptionUseCase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SubscriptionController.class)
@Import({SecurityConfig.class, SecurityTestConfig.class, MetricsTestConfig.class, ClientIdResolver.class})
class SubscriptionControllerReadIT {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private SubscriptionUseCase subscriptionUseCase;

    private final Subscription owned = new Subscription(
        "client-a", "sub-1", "payment.completed", WebhookUrl.of("https://example.com/hooks"), true);

    @Test
    void rejectsListingWithoutAToken() throws Exception {
        mockMvc.perform(get("/subscriptions")).andExpect(status().isUnauthorized());
    }

    @Test
    void listsOnlyTheCallersOwnSubscriptions() throws Exception {
        when(subscriptionUseCase.list("client-a")).thenReturn(List.of(owned));

        mockMvc.perform(get("/subscriptions").with(TestJwt.withClientId("client-a")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].subscription_id").value("sub-1"));
    }

    @Test
    void returnsASingleOwnedSubscriptionByItsId() throws Exception {
        when(subscriptionUseCase.get("client-a", "sub-1")).thenReturn(owned);

        mockMvc.perform(get("/subscriptions/sub-1").with(TestJwt.withClientId("client-a")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.event_type").value("payment.completed"))
            .andExpect(jsonPath("$.webhook_url").value("https://example.com/hooks"));
    }

    @Test
    void returnsNotFoundForAnotherClientsOrAMissingSubscription() throws Exception {
        when(subscriptionUseCase.get("client-a", "sub-of-b"))
            .thenThrow(new NotFoundException("Subscription not found"));

        mockMvc.perform(get("/subscriptions/sub-of-b").with(TestJwt.withClientId("client-a")))
            .andExpect(status().isNotFound());
    }
}
