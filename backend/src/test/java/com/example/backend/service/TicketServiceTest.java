package com.example.backend.service;

import com.example.backend.IntegrationTest;
import com.example.backend.model.NewTicket;
import com.example.backend.outbox.OutboxEvent;
import com.example.backend.outbox.OutboxEventRepository;
import com.example.backend.repository.NewTicketRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** TicketService against a real (H2) database: the ticket and its outbox event are saved together. */
@IntegrationTest
class TicketServiceTest {

    @Autowired
    private TicketService ticketService;

    @Autowired
    private OutboxEventRepository outboxRepository;

    @Autowired
    private NewTicketRepository ticketRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void create_savesTicketAndItsOutboxEvent() throws Exception {
        NewTicket saved = ticketService.create(
                new NewTicket("Laptop broken", "Screen cracked", LocalDate.of(2030, 7, 7)), "user@example.com");

        assertEquals(true, ticketRepository.existsById(saved.getId()));

        OutboxEvent event = outboxRepository.findAll().stream()
                .filter(e -> e.getMessageKey().equals(String.valueOf(saved.getId())))
                .findFirst()
                .orElseThrow(() -> new AssertionError("no outbox event for ticket " + saved.getId()));

        assertEquals("tickets.created", event.getTopic());
        assertEquals("TicketCreated", event.getEventType());
        JsonNode payload = objectMapper.readTree(event.getPayload());
        assertEquals(saved.getId().longValue(), payload.get("ticketId").asLong());
        assertEquals("Laptop broken", payload.get("name").asText());
        assertEquals("2030-07-07", payload.get("date").asText());
        assertEquals("user@example.com", payload.get("createdBy").asText());
    }
}
