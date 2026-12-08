package com.example.backend.event;

import com.example.backend.model.NewTicket;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Sends a TicketCreatedEvent to Kafka after a ticket is saved.
 *
 * The database is the source of truth: if Kafka is unavailable the ticket is still
 * created and the failure is logged; only the live notification is lost. Guaranteeing
 * delivery would need the transactional outbox pattern (save the event in the same DB
 * transaction, then relay it to Kafka).
 */
@Component
public class TicketEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(TicketEventPublisher.class);

    private final KafkaTemplate<String, TicketCreatedEvent> kafkaTemplate;
    private final String topic;

    public TicketEventPublisher(KafkaTemplate<String, TicketCreatedEvent> kafkaTemplate,
                                @Value("${app.kafka.topics.ticket-created}") String topic) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
    }

    public void publishCreated(NewTicket ticket, String createdBy) {
        TicketCreatedEvent event = new TicketCreatedEvent(
                ticket.getId(),
                ticket.getName(),
                ticket.getDescription(),
                ticket.getDate() == null ? null : ticket.getDate().toString(),
                createdBy,
                Instant.now().toString()
        );

        try {
            // Key = ticket id, so all events for one ticket land on the same partition, in order
            kafkaTemplate.send(topic, String.valueOf(ticket.getId()), event)
                    .whenComplete((result, ex) -> {
                        if (ex != null) {
                            log.warn("Could not publish TicketCreatedEvent for ticket {}: {}", ticket.getId(), ex.getMessage());
                        } else {
                            log.info("Published TicketCreatedEvent for ticket {} to {}-{}@{}", ticket.getId(),
                                    result.getRecordMetadata().topic(), result.getRecordMetadata().partition(),
                                    result.getRecordMetadata().offset());
                        }
                    });
        } catch (Exception ex) {
            // send() itself throws if the broker can't be reached within max.block.ms
            log.warn("Kafka unavailable, TicketCreatedEvent for ticket {} not published: {}", ticket.getId(), ex.getMessage());
        }
    }
}
