package com.example.backend.outbox;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.data.domain.Pageable;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OutboxRelayTest {

    private OutboxEventRepository repository;
    private KafkaTemplate<String, String> kafkaTemplate;
    private OutboxRelay relay;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        repository = mock(OutboxEventRepository.class);
        kafkaTemplate = mock(KafkaTemplate.class);
        relay = new OutboxRelay(repository, kafkaTemplate, 100, Duration.ofSeconds(1), Duration.ofDays(7));
    }

    private static OutboxEvent event(String key) {
        return new OutboxEvent("tickets.created", key, "TicketCreated", "{\"ticketId\":" + key + "}");
    }

    private static CompletableFuture<SendResult<String, String>> acked(String key) {
        RecordMetadata metadata = new RecordMetadata(new TopicPartition("tickets.created", 0), 0, 0, 0, 0, 0);
        return CompletableFuture.completedFuture(
                new SendResult<>(new ProducerRecord<>("tickets.created", key, "{}"), metadata));
    }

    private static CompletableFuture<SendResult<String, String>> failed() {
        return CompletableFuture.failedFuture(new RuntimeException("broker unavailable"));
    }

    @Test
    void sendsPendingEventsInOrder_andMarksThemPublished() {
        OutboxEvent first = event("1");
        OutboxEvent second = event("2");
        when(repository.lockNextUnpublished(any(Pageable.class))).thenReturn(List.of(first, second));
        when(kafkaTemplate.send("tickets.created", "1", first.getPayload())).thenReturn(acked("1"));
        when(kafkaTemplate.send("tickets.created", "2", second.getPayload())).thenReturn(acked("2"));

        assertEquals(2, relay.publishPending());

        InOrder order = inOrder(kafkaTemplate);
        order.verify(kafkaTemplate).send("tickets.created", "1", first.getPayload());
        order.verify(kafkaTemplate).send("tickets.created", "2", second.getPayload());
        assertNotNull(first.getPublishedAt());
        assertNotNull(second.getPublishedAt());
    }

    @Test
    void whenKafkaFails_stopsTheBatch_andLeavesEventsForTheNextRun() {
        OutboxEvent first = event("1");
        OutboxEvent second = event("2");
        when(repository.lockNextUnpublished(any(Pageable.class))).thenReturn(List.of(first, second));
        when(kafkaTemplate.send("tickets.created", "1", first.getPayload())).thenReturn(failed());

        assertEquals(0, relay.publishPending());

        // The failed event is kept with its error, and the later one isn't sent ahead of it
        assertNull(first.getPublishedAt());
        assertEquals(1, first.getAttempts());
        assertNotNull(first.getLastError());
        assertNull(second.getPublishedAt());
        verify(kafkaTemplate, never()).send("tickets.created", "2", second.getPayload());
    }

    @Test
    void retriesSucceedOnceKafkaIsBack() {
        OutboxEvent pending = event("1");
        when(repository.lockNextUnpublished(any(Pageable.class))).thenReturn(List.of(pending));
        when(kafkaTemplate.send(anyString(), anyString(), anyString())).thenReturn(failed(), acked("1"));

        assertEquals(0, relay.publishPending()); // Kafka down
        assertEquals(1, relay.publishPending()); // Kafka back

        assertNotNull(pending.getPublishedAt());
        assertEquals(1, pending.getAttempts());
        assertNull(pending.getLastError());
    }

    @Test
    void nothingPending_sendsNothing() {
        when(repository.lockNextUnpublished(any(Pageable.class))).thenReturn(List.of());

        assertEquals(0, relay.publishPending());

        verify(kafkaTemplate, never()).send(anyString(), anyString(), anyString());
    }
}
