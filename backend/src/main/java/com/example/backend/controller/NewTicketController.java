package com.example.backend.controller;

import com.example.backend.model.NewTicket;
import com.example.backend.repository.NewTicketRepository;
import com.example.backend.service.TicketService;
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
    private final TicketService ticketService;

    public NewTicketController(NewTicketRepository newTicketRepository, TicketService ticketService) {
        this.newTicketRepository = newTicketRepository;
        this.ticketService = ticketService;
    }

    /** Saves the ticket and queues its TicketCreated event (sent to Kafka by OutboxRelay). */
    @PostMapping("/create")
    public NewTicket createTicket(@RequestBody NewTicket ticket, Principal principal) {
        return ticketService.create(ticket, principal.getName());
    }

    @GetMapping
    public List<NewTicket> getAllTickets() {
        return newTicketRepository.findAll();
    }
}
