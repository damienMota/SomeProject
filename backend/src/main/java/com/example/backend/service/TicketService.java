package com.example.backend.service;

import com.example.backend.event.TicketCreatedEvent;
import com.example.backend.model.NewTicket;
import com.example.backend.outbox.OutboxEvent;
import com.example.backend.outbox.OutboxEventRepository;
import com.example.backend.repository.NewTicketRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class TicketService {

    static final String TICKET_CREATED = "TicketCreated";

    private final NewTicketRepository ticketRepository;
    private final OutboxEventRepository outboxRepository;
    private final ObjectMapper objectMapper;
    private final String ticketCreatedTopic;

    public TicketService(NewTicketRepository ticketRepository,
                         OutboxEventRepository outboxRepository,
                         ObjectMapper objectMapper,
                         @Value("${app.kafka.topics.ticket-created}") String ticketCreatedTopic) {
        this.ticketRepository = ticketRepository;
        this.outboxRepository = outboxRepository;
        this.objectMapper = objectMapper;
        this.ticketCreatedTopic = ticketCreatedTopic;
    }

    /**
     * Saves the ticket and its TicketCreated event in one database transaction.
     *
     * Nothing talks to Kafka here. If Kafka is down the ticket is still created, and the
     * event waits in the outbox until OutboxRelay can send it. If the transaction rolls
     * back, neither the ticket nor the event exists, so no event is ever sent for a ticket
     * that wasn't saved.
     */
    @Transactional
    public NewTicket create(NewTicket ticket, String createdBy) {
        NewTicket saved = ticketRepository.save(ticket);

        TicketCreatedEvent event = new TicketCreatedEvent(
                saved.getId(),
                saved.getName(),
                saved.getDescription(),
                saved.getDate() == null ? null : saved.getDate().toString(),
                createdBy,
                Instant.now().toString());

        outboxRepository.save(new OutboxEvent(
                ticketCreatedTopic, String.valueOf(saved.getId()), TICKET_CREATED, toJson(event)));
        return saved;
    }

    private String toJson(TicketCreatedEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialize " + event, e);
        }
    }
}
