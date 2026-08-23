package com.cobre.notifications.api.core.usecase;

import com.cobre.notifications.api.core.domain.Subscription;
import com.cobre.notifications.api.core.domain.WebhookUrl;
import com.cobre.notifications.api.core.domain.exception.ConflictException;
import com.cobre.notifications.api.core.domain.exception.InvalidRequestException;
import com.cobre.notifications.api.core.domain.exception.NotFoundException;
import com.cobre.notifications.api.core.ports.out.SubscriptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** All subscription-flow use case tests: create, list, get, update, deactivate (US-4..US-6). */
@ExtendWith(MockitoExtension.class)
class SubscriptionUseCaseTest {

    @Mock
    private SubscriptionRepository repository;

    private SubscriptionUseCaseImpl useCase;

    private final Subscription owned = new Subscription(
        "client-a", "sub-1", "payment.completed", WebhookUrl.of("https://example.com/hooks"), true);

    @BeforeEach
    void setUp() {
        useCase = new SubscriptionUseCaseImpl(repository);
    }

    // --- create (US-4) ---

    @Test
    void createsAnActiveSubscriptionOwnedByTheCallersClientId() {
        when(repository.existsActiveByEventTypeAndWebhookUrl("client-a", "payment.completed", "https://example.com/hooks"))
            .thenReturn(false);
        when(repository.create(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Subscription result = useCase.create("client-a", "payment.completed", "https://example.com/hooks");

        assertThat(result.clientId()).isEqualTo("client-a");
        assertThat(result.eventType()).isEqualTo("payment.completed");
        assertThat(result.webhookUrl().value()).isEqualTo("https://example.com/hooks");
        assertThat(result.active()).isTrue();
        assertThat(result.subscriptionId()).isNotBlank();
    }

    @Test
    void ignoresAnyClientIdSuppliedByTheCallerBySimplyNeverAcceptingOne() {
        // The use case signature itself has no client_id parameter beyond the trusted one derived
        // from the token (FR-014) - this test documents that guarantee via the API shape.
        when(repository.existsActiveByEventTypeAndWebhookUrl(any(), any(), any())).thenReturn(false);
        when(repository.create(any())).thenAnswer(invocation -> invocation.getArgument(0));

        useCase.create("client-a", "payment.completed", "https://example.com/hooks");

        ArgumentCaptor<Subscription> captor = ArgumentCaptor.forClass(Subscription.class);
        verify(repository).create(captor.capture());
        assertThat(captor.getValue().clientId()).isEqualTo("client-a");
    }

    @Test
    void rejectsAnUnsafeWebhookUrlWithoutCallingTheRepository() {
        assertThatThrownBy(() -> useCase.create("client-a", "payment.completed", "http://example.com/hooks"))
            .isInstanceOf(InvalidRequestException.class);

        verify(repository, never()).create(any());
    }

    @Test
    void rejectsAnExactDuplicateOfAnExistingActiveSubscription() {
        when(repository.existsActiveByEventTypeAndWebhookUrl("client-a", "payment.completed", "https://example.com/hooks"))
            .thenReturn(true);

        assertThatThrownBy(() -> useCase.create("client-a", "payment.completed", "https://example.com/hooks"))
            .isInstanceOf(ConflictException.class);

        verify(repository, never()).create(any());
    }

    @Test
    void allowsADifferentWebhookUrlForTheSameEventType() {
        when(repository.existsActiveByEventTypeAndWebhookUrl(eq("client-a"), eq("payment.completed"), any()))
            .thenReturn(false);
        when(repository.create(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Subscription result = useCase.create("client-a", "payment.completed", "https://example.org/hooks");

        assertThat(result.webhookUrl().value()).isEqualTo("https://example.org/hooks");
    }

    // --- list / get (US-5) ---

    @Test
    void listReturnsOnlyTheCallersOwnSubscriptions() {
        when(repository.listByClient("client-a")).thenReturn(List.of(owned));

        List<Subscription> result = useCase.list("client-a");

        assertThat(result).containsExactly(owned);
    }

    @Test
    void listReturnsAnEmptyListWhenTheClientHasNoSubscriptions() {
        when(repository.listByClient("client-a")).thenReturn(List.of());

        assertThat(useCase.list("client-a")).isEmpty();
    }

    @Test
    void getReturnsTheSubscriptionWhenOwnedByTheCaller() {
        when(repository.findById("client-a", "sub-1")).thenReturn(Optional.of(owned));

        assertThat(useCase.get("client-a", "sub-1")).isEqualTo(owned);
    }

    @Test
    void getThrowsNotFoundWhenNotOwnedOrMissing() {
        when(repository.findById("client-a", "sub-of-b")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.get("client-a", "sub-of-b"))
            .isInstanceOf(NotFoundException.class);
    }

    // --- update / deactivate (US-6) ---

    @Test
    void updatesTheWebhookUrlOfAnOwnedSubscription() {
        when(repository.findById("client-a", "sub-1")).thenReturn(Optional.of(owned));
        when(repository.update(any())).thenAnswer(invocation -> invocation.getArgument(0));

        Subscription result = useCase.update("client-a", "sub-1", "https://example.org/hooks");

        assertThat(result.webhookUrl().value()).isEqualTo("https://example.org/hooks");
        assertThat(result.subscriptionId()).isEqualTo("sub-1");
    }

    @Test
    void rejectsAnUnsafeReplacementUrlWithoutUpdating() {
        when(repository.findById("client-a", "sub-1")).thenReturn(Optional.of(owned));

        assertThatThrownBy(() -> useCase.update("client-a", "sub-1", "http://example.com/hooks"))
            .isInstanceOf(InvalidRequestException.class);

        verify(repository, never()).update(any());
    }

    @Test
    void updateThrowsNotFoundWhenTheSubscriptionIsNotOwnedOrMissing() {
        when(repository.findById("client-a", "sub-of-b")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.update("client-a", "sub-of-b", "https://example.com/hooks"))
            .isInstanceOf(NotFoundException.class);

        verify(repository, never()).update(any());
    }

    @Test
    void marksAnOwnedSubscriptionInactiveWithoutDeletingIt() {
        when(repository.findById("client-a", "sub-1")).thenReturn(Optional.of(owned));
        when(repository.update(any())).thenAnswer(invocation -> invocation.getArgument(0));

        useCase.deactivate("client-a", "sub-1");

        ArgumentCaptor<Subscription> captor = ArgumentCaptor.forClass(Subscription.class);
        verify(repository).update(captor.capture());
        assertThat(captor.getValue().active()).isFalse();
        assertThat(captor.getValue().subscriptionId()).isEqualTo("sub-1");
    }

    @Test
    void deactivateThrowsNotFoundWhenTheSubscriptionIsNotOwnedOrMissing() {
        when(repository.findById("client-a", "sub-of-b")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.deactivate("client-a", "sub-of-b"))
            .isInstanceOf(NotFoundException.class);

        verify(repository, never()).update(any());
    }
}
