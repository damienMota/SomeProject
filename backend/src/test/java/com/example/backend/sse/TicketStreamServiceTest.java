package com.example.backend.sse;

import com.example.backend.event.TicketCreatedEvent;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TicketStreamServiceTest {

    private static final TicketCreatedEvent EVENT = new TicketCreatedEvent(
            7L, "Printer jam", "Floor 2", "2030-01-15", "user@example.com", "2030-01-15T10:00:00Z");

    private final TicketStreamService service = new TicketStreamService();

    @Test
    void subscribe_registersClient_withThirtyMinuteTimeout() {
        SseEmitter emitter = service.subscribe();

        assertEquals(1, service.clientCount());
        assertEquals(TicketStreamService.STREAM_TIMEOUT_MS, emitter.getTimeout());
    }

    @Test
    void broadcast_reachesConnectedClientsWithoutError() {
        service.subscribe();
        service.subscribe();

        assertDoesNotThrow(() -> service.broadcast(EVENT));
        assertEquals(2, service.clientCount());
    }

    @Test
    void broadcast_dropsClientsThatHaveDisconnected() {
        SseEmitter gone = service.subscribe();
        service.subscribe();
        gone.complete(); // further sends to it now fail

        service.broadcast(EVENT);

        assertEquals(1, service.clientCount());
    }

    @Test
    void onShutdown_closesEveryStream() {
        SseEmitter first = service.subscribe();
        SseEmitter second = service.subscribe();

        service.closeAllStreams();

        assertEquals(0, service.clientCount());
        // Completed emitters refuse further sends
        assertThrows(IllegalStateException.class, () -> first.send("x"));
        assertThrows(IllegalStateException.class, () -> second.send("x"));
    }

    @Test
    void heartbeat_dropsClientsThatHaveDisconnected() {
        service.subscribe().complete();

        service.heartbeat();

        assertEquals(0, service.clientCount());
    }
}
