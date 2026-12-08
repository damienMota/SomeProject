package com.example.backend.controller;

import com.example.backend.event.TicketEventPublisher;
import com.example.backend.model.NewTicket;
import com.example.backend.repository.NewTicketRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.List;

@RestController
@RequestMapping("/api/newticket")
public class NewTicketController {

    private final NewTicketRepository newTicketRepository;
    private final TicketEventPublisher ticketEventPublisher;

    public NewTicketController(NewTicketRepository newTicketRepository, TicketEventPublisher ticketEventPublisher) {
        this.newTicketRepository = newTicketRepository;
        this.ticketEventPublisher = ticketEventPublisher;
    }

    /** Saves the ticket, then announces it on Kafka so live views can update. */
    @PostMapping("/create")
    public NewTicket createTicket(@RequestBody NewTicket ticket, Principal principal) {
        NewTicket saved = newTicketRepository.save(ticket);
        ticketEventPublisher.publishCreated(saved, principal.getName());
        return saved;
    }

    @GetMapping
    public List<NewTicket> getAllTickets() {
        return newTicketRepository.findAll();
    }
}
