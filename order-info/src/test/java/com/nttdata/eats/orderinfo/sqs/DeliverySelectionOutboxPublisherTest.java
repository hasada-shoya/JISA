package com.nttdata.eats.orderinfo.sqs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

@ExtendWith(MockitoExtension.class)
class DeliverySelectionOutboxPublisherTest {

    @Mock
    private DeliverySelectionOutboxRepository outboxRepository;

    @Mock
    private DeliverySelectionQueueSender queueSender;

    @Test
    void should_markPublished_when_sqsSendSucceeds() {
        DeliverySelectionOutboxEntity event = pendingEvent();
        when(outboxRepository.findPendingForUpdate(any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.of(event));
        doNothing().when(queueSender).publish(event);

        new DeliverySelectionOutboxPublisher(outboxRepository, queueSender).publishPending();

        assertThat(event.getStatus()).isEqualTo("PUBLISHED");
        assertThat(event.getPublishedAt()).isNotNull();
        verify(outboxRepository).save(event);
    }

    @Test
    void should_keepPendingAndDelayRetry_when_sqsSendFails() {
        DeliverySelectionOutboxEntity event = pendingEvent();
        LocalDateTime originalAvailableAt = event.getAvailableAt();
        when(outboxRepository.findPendingForUpdate(any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.of(event));
        doThrow(new RuntimeException("SQS unavailable")).when(queueSender).publish(event);

        new DeliverySelectionOutboxPublisher(outboxRepository, queueSender).publishPending();

        ArgumentCaptor<DeliverySelectionOutboxEntity> captor =
                ArgumentCaptor.forClass(DeliverySelectionOutboxEntity.class);
        verify(outboxRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("PENDING");
        assertThat(captor.getValue().getAttemptCount()).isEqualTo(1);
        assertThat(captor.getValue().getAvailableAt()).isAfter(originalAvailableAt);
    }

    private DeliverySelectionOutboxEntity pendingEvent() {
        DeliverySelectionOutboxEntity event = new DeliverySelectionOutboxEntity();
        event.setEventId("event-001");
        event.setOrderId("order-001");
        event.setSelectionRequestId("selection-001");
        event.setPayload("{}");
        event.setStatus("PENDING");
        event.setAttemptCount(0);
        event.setAvailableAt(LocalDateTime.now());
        event.setCreatedAt(LocalDateTime.now());
        return event;
    }
}
