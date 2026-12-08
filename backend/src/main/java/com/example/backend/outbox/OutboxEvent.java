package com.example.backend.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * An event waiting to be sent to Kafka (transactional outbox pattern).
 *
 * It's written in the same database transaction as the change it describes, so either both
 * the ticket and its event are saved or neither is. OutboxRelay then sends unpublished rows
 * to Kafka and stamps publishedAt.
 */
@Entity
@Table(name = "outbox_events", indexes = @Index(name = "idx_outbox_unpublished", columnList = "published_at, id"))
public class OutboxEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Kafka topic to send to. */
    @Column(nullable = false)
    private String topic;

    /** Kafka message key; the ticket id, so one ticket's events stay in order on one partition. */
    @Column(name = "message_key", nullable = false)
    private String messageKey;

    /** e.g. "TicketCreated"; useful when reading the table. */
    @Column(name = "event_type", nullable = false)
    private String eventType;

    /** The event as JSON, exactly as it will be sent. */
    @Column(nullable = false, length = 4000)
    private String payload;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** Null until the event has been sent to Kafka. */
    @Column(name = "published_at")
    private Instant publishedAt;

    /** How many sends have failed so far. */
    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_error", length = 1000)
    private String lastError;

    protected OutboxEvent() {
        // for JPA
    }

    public OutboxEvent(String topic, String messageKey, String eventType, String payload) {
        this.topic = topic;
        this.messageKey = messageKey;
        this.eventType = eventType;
        this.payload = payload;
        this.createdAt = Instant.now();
    }

    public void markPublished() {
        this.publishedAt = Instant.now();
        this.lastError = null;
    }

    public void recordFailure(String error) {
        this.attempts++;
        this.lastError = error == null ? null : error.substring(0, Math.min(error.length(), 1000));
    }

    public Long getId() { return id; }
    public String getTopic() { return topic; }
    public String getMessageKey() { return messageKey; }
    public String getEventType() { return eventType; }
    public String getPayload() { return payload; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getPublishedAt() { return publishedAt; }
    public int getAttempts() { return attempts; }
    public String getLastError() { return lastError; }
}
