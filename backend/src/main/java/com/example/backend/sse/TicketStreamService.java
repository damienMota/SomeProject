package com.example.backend.sse;

import com.example.backend.event.TicketCreatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Keeps track of the browsers connected to the live ticket stream and pushes events to them.
 *
 * Server-Sent Events: the browser opens one long-lived HTTP response and the server
 * writes "event:/data:" lines into it whenever something happens. It's one-way
 * (server to browser), which is all a live list needs, and it's plain HTTP.
 */
@Service
public class TicketStreamService {

    private static final Logger log = LoggerFactory.getLogger(TicketStreamService.class);

    /** Close each stream after 30 minutes; the browser reconnects automatically. */
    static final long STREAM_TIMEOUT_MS = Duration.ofMinutes(30).toMillis();

    static final String TICKET_CREATED = "ticket-created";

    // Thread-safe: Kafka listener threads broadcast while web threads add and remove clients
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(STREAM_TIMEOUT_MS);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> {
            emitters.remove(emitter);
            emitter.complete();
        });
        emitter.onError(ex -> emitters.remove(emitter));

        // Send something straight away so the browser knows the stream is open
        send(emitter, SseEmitter.event().name("connected").data("ok"));
        return emitter;
    }

    /** Pushes a new ticket to every connected browser. */
    public void broadcast(TicketCreatedEvent event) {
        log.info("Pushing ticket {} to {} live client(s)", event.ticketId(), emitters.size());
        for (SseEmitter emitter : emitters) {
            send(emitter, SseEmitter.event()
                    .name(TICKET_CREATED)
                    .id(String.valueOf(event.ticketId()))
                    .data(event));
        }
    }

    /**
     * A comment line every 25 seconds keeps idle connections open through proxies and
     * lets the server notice browsers that have gone away.
     */
    @Scheduled(fixedRate = 25_000)
    public void heartbeat() {
        for (SseEmitter emitter : emitters) {
            send(emitter, SseEmitter.event().comment("keep-alive"));
        }
    }

    /**
     * When this instance starts shutting down (e.g. Kubernetes replacing the pod), close every
     * stream right away. Otherwise graceful shutdown would wait for these never-ending requests,
     * leaving browsers attached to an instance that no longer receives events. Closed streams
     * make browsers reconnect at once, and the Service routes them to a healthy instance.
     */
    @EventListener(ContextClosedEvent.class)
    public void closeAllStreams() {
        log.info("Shutting down: closing {} live stream(s) so clients reconnect elsewhere", emitters.size());
        for (SseEmitter emitter : emitters) {
            emitter.complete();
        }
        emitters.clear();
    }

    int clientCount() {
        return emitters.size();
    }

    private void send(SseEmitter emitter, SseEmitter.SseEventBuilder event) {
        try {
            emitter.send(event);
        } catch (IOException | IllegalStateException ex) {
            // The browser disconnected; forget this client
            emitters.remove(emitter);
        }
    }
}
