package com.example.backend.controller;

import com.example.backend.sse.TicketStreamService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * GET /api/tickets/stream: a Server-Sent Events stream of newly created tickets.
 * Admin only (see SecurityConfig), authenticated with the usual Bearer token.
 */
@RestController
@RequestMapping("/api/tickets")
public class TicketStreamController {

    private final TicketStreamService ticketStreamService;

    public TicketStreamController(TicketStreamService ticketStreamService) {
        this.ticketStreamService = ticketStreamService;
    }

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream() {
        return ticketStreamService.subscribe();
    }
}
