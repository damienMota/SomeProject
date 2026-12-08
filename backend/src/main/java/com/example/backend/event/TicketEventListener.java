package com.example.backend.event;

import com.example.backend.sse.TicketStreamService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Consumes ticket events from Kafka and forwards them to connected browsers.
 *
 * The API doesn't push to browsers directly when a ticket is saved. Going through Kafka
 * means every backend instance (each with its own SSE clients) sees every event, and
 * other services can consume the same topic later, e.g. notifications or an audit log,
 * without changing the ticket code.
 */
@Component
public class TicketEventListener {

    private final TicketStreamService ticketStreamService;

    public TicketEventListener(TicketStreamService ticketStreamService) {
        this.ticketStreamService = ticketStreamService;
    }

    @KafkaListener(topics = "${app.kafka.topics.ticket-created}")
    public void onTicketCreated(TicketCreatedEvent event) {
        ticketStreamService.broadcast(event);
    }
}
