package com.cobre.notifications.api.core.usecase;

import com.cobre.notifications.api.core.domain.DeliveryStatus;
import com.cobre.notifications.api.core.domain.DeliveryTask;
import com.cobre.notifications.api.core.domain.NotificationEvent;
import com.cobre.notifications.api.core.domain.NotificationFilter;
import com.cobre.notifications.api.core.domain.Page;
import com.cobre.notifications.api.core.domain.WebhookUrl;
import com.cobre.notifications.api.core.domain.exception.ConflictException;
import com.cobre.notifications.api.core.domain.exception.InvalidRequestException;
import com.cobre.notifications.api.core.domain.exception.NotFoundException;
import com.cobre.notifications.api.core.ports.out.DeliveryTaskPublisher;
import com.cobre.notifications.api.core.ports.out.NotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** All notification-flow use case tests: list (US-1), detail (US-2), replay (US-3). */
@ExtendWith(MockitoExtension.class)
class NotificationUseCaseTest {

    @Mock
    private NotificationRepository repository;

    @Mock
    private DeliveryTaskPublisher publisher;

    private NotificationUseCaseImpl useCase;

    private final NotificationEvent sample = new NotificationEvent(
        "client-a", "evt-1", "payment.completed", DeliveryStatus.COMPLETED,
        Instant.parse("2026-08-01T00:00:00Z"), 1, null,
        WebhookUrl.of("https://example.com/hooks"));

    @BeforeEach
    void setUp() {
        useCase = new NotificationUseCaseImpl(repository, publisher);
    }

    private NotificationEvent notification(DeliveryStatus status) {
        return new NotificationEvent(
            "client-a", "evt-1", "payment.completed", status,
            Instant.parse("2026-08-01T00:00:00Z"), 3, status == DeliveryStatus.FAILED ? "timeout" : null,
            WebhookUrl.of("https://example.com/hooks"));
    }

    // --- list (US-1) ---

    @Test
    void listDelegatesToRepositoryScopedByClientId() {
        NotificationFilter filter = new NotificationFilter(null, null, null, 50);
        Page<NotificationEvent> page = Page.of(List.of(sample), null);
        when(repository.query(eq("client-a"), any(), eq(null))).thenReturn(page);

        Page<NotificationEvent> result = useCase.list("client-a", filter, null);

        assertThat(result).isEqualTo(page);
        verify(repository).query("client-a", filter, null);
    }

    @Test
    void listReturnsEmptyPageWhenRepositoryHasNoMatches() {
        NotificationFilter filter = new NotificationFilter(null, null, DeliveryStatus.FAILED, 50);
        when(repository.query(any(), any(), any())).thenReturn(Page.of(List.of(), null));

        Page<NotificationEvent> result = useCase.list("client-a", filter, null);

        assertThat(result.items()).isEmpty();
        assertThat(result.nextCursor()).isNull();
    }

    @Test
    void listRejectsAnInvertedDateRangeWithoutCallingTheRepository() {
        NotificationFilter invertedRange = new NotificationFilter(
            Instant.parse("2026-08-10T00:00:00Z"), Instant.parse("2026-08-01T00:00:00Z"),
            null, 50);

        assertThatThrownBy(() -> useCase.list("client-a", invertedRange, null))
            .isInstanceOf(InvalidRequestException.class);
    }

    // --- get (US-2) ---

    @Test
    void getReturnsTheNotificationWhenOwnedByTheCaller() {
        when(repository.findById("client-a", "evt-1")).thenReturn(Optional.of(sample));

        NotificationEvent result = useCase.get("client-a", "evt-1");

        assertThat(result).isEqualTo(sample);
    }

    @Test
    void getThrowsNotFoundWhenTheRepositoryHasNoMatchForThisClient() {
        when(repository.findById("client-a", "evt-other-client")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.get("client-a", "evt-other-client"))
            .isInstanceOf(NotFoundException.class);
    }

    @Test
    void getThrowsNotFoundWhenTheNotificationDoesNotExistAtAll() {
        when(repository.findById("client-a", "does-not-exist")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.get("client-a", "does-not-exist"))
            .isInstanceOf(NotFoundException.class);
    }

    // --- replay (US-3) ---

    @Test
    void replayPublishesADeliveryTaskReusingTheSameIdWhenFailed() {
        when(repository.findById("client-a", "evt-1")).thenReturn(Optional.of(notification(DeliveryStatus.FAILED)));

        useCase.replay("client-a", "evt-1");

        verify(publisher).publish(new DeliveryTask(
            "client-a", "evt-1", "payment.completed", WebhookUrl.of("https://example.com/hooks")));
    }

    @Test
    void replayRejectsReplayOfACompletedNotificationWithoutPublishing() {
        when(repository.findById("client-a", "evt-1")).thenReturn(Optional.of(notification(DeliveryStatus.COMPLETED)));

        assertThatThrownBy(() -> useCase.replay("client-a", "evt-1"))
            .isInstanceOf(ConflictException.class);

        verify(publisher, never()).publish(any());
    }

    @Test
    void replayRejectsReplayOfAMissingOrOtherClientsNotification() {
        when(repository.findById("client-a", "does-not-exist")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.replay("client-a", "does-not-exist"))
            .isInstanceOf(NotFoundException.class);

        verify(publisher, never()).publish(any());
    }
}
