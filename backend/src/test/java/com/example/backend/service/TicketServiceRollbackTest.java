package com.example.backend.service;

import com.example.backend.IntegrationTest;
import com.example.backend.model.NewTicket;
import com.example.backend.outbox.OutboxEvent;
import com.example.backend.outbox.OutboxEventRepository;
import com.example.backend.repository.NewTicketRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * The point of the outbox: the ticket and its event commit or roll back together.
 * If the event can't be saved, the ticket must not be saved either.
 */
@IntegrationTest
class TicketServiceRollbackTest {

    @Autowired
    private TicketService ticketService;

    @Autowired
    private NewTicketRepository ticketRepository;

    @MockBean
    private OutboxEventRepository outboxRepository;

    @Test
    void whenTheEventCannotBeSaved_theTicketIsRolledBack() {
        when(outboxRepository.save(any(OutboxEvent.class))).thenThrow(new IllegalStateException("outbox insert failed"));
        long before = ticketRepository.count();

        assertThrows(IllegalStateException.class, () -> ticketService.create(
                new NewTicket("Should not exist", "rolled back", LocalDate.of(2030, 8, 8)), "user@example.com"));

        assertEquals(before, ticketRepository.count());
    }
}
