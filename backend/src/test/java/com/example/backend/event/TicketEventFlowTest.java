package com.example.backend.event;

import com.example.backend.IntegrationTest;
import com.example.backend.outbox.OutboxEventRepository;
import com.example.backend.service.JwtTokenProvider;
import com.example.backend.sse.TicketStreamService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.http.MediaType;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.test.utils.ContainerTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;

import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The whole event path with a real (in-process) Kafka broker:
 *   POST /api/newticket/create -> ticket + outbox row (one transaction) -> OutboxRelay -> Kafka topic
 *   -> TicketEventListener -> TicketStreamService.broadcast (which pushes to SSE clients)
 */
@IntegrationTest
@AutoConfigureMockMvc
class TicketEventFlowTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private KafkaListenerEndpointRegistry listenerRegistry;

    @Autowired
    private OutboxEventRepository outboxRepository;

    @SpyBean
    private TicketStreamService ticketStreamService;

    @BeforeEach
    void waitForConsumer() {
        // The consumer starts at the latest offset, so it must own its partitions before we
        // publish, or it would skip the event. The topic has 3 partitions.
        for (MessageListenerContainer container : listenerRegistry.getListenerContainers()) {
            ContainerTestUtils.waitForAssignment(container, 3);
        }
    }

    @Test
    void creatingTicket_isPublishedToKafka_andBroadcastToLiveClients() throws Exception {
        String bearer = "Bearer " + jwtTokenProvider.generateToken("user@example.com", "user");

        mockMvc.perform(post("/api/newticket/create")
                        .header("Authorization", bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"VPN down\",\"description\":\"Building 3\",\"date\":\"2030-03-03\"}"))
                .andExpect(status().isOk());

        verify(ticketStreamService, timeout(15_000)).broadcast(argThat(event ->
                event.ticketId() != null
                        && "VPN down".equals(event.name())
                        && "Building 3".equals(event.description())
                        && "2030-03-03".equals(event.date())
                        && "user@example.com".equals(event.createdBy())));

        // And the relay has marked the outbox row as sent
        await().atMost(Duration.ofSeconds(10)).until(() -> outboxRepository.findAll().stream()
                .anyMatch(e -> e.getPayload().contains("\"name\":\"VPN down\"") && e.getPublishedAt() != null));
    }
}
