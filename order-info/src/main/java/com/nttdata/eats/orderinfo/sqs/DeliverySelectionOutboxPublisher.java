package com.nttdata.eats.orderinfo.sqs;

import java.time.LocalDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** PENDINGのOutboxをSQSへ送信し、失敗時は再試行可能な状態を維持する。 */
@Component
public class DeliverySelectionOutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(DeliverySelectionOutboxPublisher.class);
    private static final int BATCH_SIZE = 20;
    private static final long RETRY_DELAY_SECONDS = 30;

    private final DeliverySelectionOutboxRepository outboxRepository;
    private final DeliverySelectionQueueSender queueSender;

    public DeliverySelectionOutboxPublisher(
            DeliverySelectionOutboxRepository outboxRepository,
            DeliverySelectionQueueSender queueSender) {
        this.outboxRepository = outboxRepository;
        this.queueSender = queueSender;
    }

    @Scheduled(fixedDelayString = "${eats.sqs.outbox-poll-interval-ms:5000}")
    @Transactional
    public void publishPending() {
        LocalDateTime now = LocalDateTime.now();
        List<DeliverySelectionOutboxEntity> events = outboxRepository.findPendingForUpdate(
                now, PageRequest.of(0, BATCH_SIZE));
        for (DeliverySelectionOutboxEntity event : events) {
            publish(event, now);
        }
    }

    private void publish(DeliverySelectionOutboxEntity event, LocalDateTime now) {
        try {
            queueSender.publish(event);
            event.setStatus("PUBLISHED");
            event.setPublishedAt(now);
            outboxRepository.save(event);
        } catch (RuntimeException ex) {
            event.setAttemptCount(event.getAttemptCount() + 1);
            event.setAvailableAt(now.plusSeconds(RETRY_DELAY_SECONDS));
            outboxRepository.save(event);
            log.warn(
                    "配達員選定Outbox送信失敗。再試行します: eventId={}, orderId={}, attemptCount={}",
                    event.getEventId(),
                    event.getOrderId(),
                    event.getAttemptCount(),
                    ex);
        }
    }
}
