package com.example.backend.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Sends events from the outbox table to Kafka.
 *
 * Every second it takes the oldest unpublished events, sends each one and waits for Kafka
 * to acknowledge it, then marks it published. If a send fails, the batch stops there, so
 * events go out in order, and the remaining rows are retried on the next run. Nothing is
 * lost while Kafka is down; events are delayed until it's back.
 *
 * Delivery is at-least-once: if the app crashes after Kafka acknowledged a send but before
 * the row was marked published, that event is sent again. Consumers must tolerate
 * duplicates (the frontend ignores a ticket id it already has).
 */
@Component
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final OutboxEventRepository repository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final int batchSize;
    private final Duration sendTimeout;
    private final Duration retention;

    public OutboxRelay(OutboxEventRepository repository,
                       KafkaTemplate<String, String> kafkaTemplate,
                       @Value("${app.outbox.batch-size:100}") int batchSize,
                       @Value("${app.outbox.send-timeout:5s}") Duration sendTimeout,
                       @Value("${app.outbox.retention:7d}") Duration retention) {
        this.repository = repository;
        this.kafkaTemplate = kafkaTemplate;
        this.batchSize = batchSize;
        this.sendTimeout = sendTimeout;
        this.retention = retention;
    }

    /** Returns how many events were published in this run. */
    @Scheduled(fixedDelayString = "${app.outbox.poll-interval:PT1S}")
    @Transactional
    public int publishPending() {
        List<OutboxEvent> batch = repository.lockNextUnpublished(PageRequest.of(0, batchSize));
        int published = 0;
        for (OutboxEvent event : batch) {
            try {
                SendResult<String, String> result = kafkaTemplate
                        .send(event.getTopic(), event.getMessageKey(), event.getPayload())
                        .get(sendTimeout.toMillis(), TimeUnit.MILLISECONDS);
                event.markPublished();
                published++;
                log.info("Published outbox event {} ({} for key {}) to {}-{}@{}", event.getId(), event.getEventType(),
                        event.getMessageKey(), result.getRecordMetadata().topic(),
                        result.getRecordMetadata().partition(), result.getRecordMetadata().offset());
            } catch (Exception ex) {
                if (ex instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                event.recordFailure(ex.getMessage());
                log.warn("Kafka send failed for outbox event {} (attempt {}), will retry: {}",
                        event.getId(), event.getAttempts(), ex.getMessage());
                break; // keep order: don't send later events before this one
            }
        }
        // Changes to the loaded rows are saved when the transaction commits
        return published;
    }

    /** Once a day, delete published events older than the retention period. */
    @Scheduled(cron = "${app.outbox.cleanup-cron:0 0 3 * * *}")
    @Transactional
    public void deleteOldPublished() {
        int deleted = repository.deletePublishedBefore(Instant.now().minus(retention));
        if (deleted > 0) {
            log.info("Deleted {} published outbox events older than {}", deleted, retention);
        }
    }
}
