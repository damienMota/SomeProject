package com.example.backend.config;

import com.example.backend.service.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import com.example.backend.IntegrationTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end checks of the access rules in SecurityConfig, using the real security filter
 * chain and JWT filter with an in-memory H2 database.
 *
 *   no / invalid / expired token -> 401
 *   valid token, wrong role      -> 403
 *   valid token, right role      -> 200
 */
@IntegrationTest
@AutoConfigureMockMvc
class SecurityRulesTest {

    private static final String TICKET_JSON =
            "{\"name\":\"Printer jam\",\"description\":\"Floor 2\",\"date\":\"2030-01-15\"}";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    private String bearer(String role) {
        return "Bearer " + jwtTokenProvider.generateToken(role + "@example.com", role);
    }

    @Test
    void listingTickets_withoutToken_is401() throws Exception {
        mockMvc.perform(get("/api/get-tickets"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void listingTickets_asUser_is403() throws Exception {
        mockMvc.perform(get("/api/get-tickets").header("Authorization", bearer("user")))
                .andExpect(status().isForbidden());
    }

    @Test
    void listingTickets_asAdmin_is200() throws Exception {
        mockMvc.perform(get("/api/get-tickets").header("Authorization", bearer("admin")))
                .andExpect(status().isOk());
    }

    @Test
    void creatingTicket_asUser_is200() throws Exception {
        mockMvc.perform(post("/api/newticket/create")
                        .header("Authorization", bearer("user"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TICKET_JSON))
                .andExpect(status().isOk());
    }

    @Test
    void creatingTicket_withoutToken_is401() throws Exception {
        mockMvc.perform(post("/api/newticket/create")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TICKET_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredToken_is401() throws Exception {
        long original = jwtTokenProvider.getExpirationMs();
        String expired;
        try {
            jwtTokenProvider.setExpirationMs(-1_000);
            expired = jwtTokenProvider.generateToken("admin@example.com", "admin");
        } finally {
            jwtTokenProvider.setExpirationMs(original);
        }

        mockMvc.perform(get("/api/get-tickets").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void garbageToken_is401() throws Exception {
        mockMvc.perform(get("/api/get-tickets").header("Authorization", "Bearer not.a.real.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void healthProbes_needNoToken() throws Exception {
        mockMvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
        mockMvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
    }

    @Test
    void otherActuatorEndpoints_areNotExposed() throws Exception {
        mockMvc.perform(get("/actuator/env").header("Authorization", bearer("admin")))
                .andExpect(status().isNotFound());
    }

    @Test
    void liveStream_withoutToken_is401() throws Exception {
        mockMvc.perform(get("/api/tickets/stream"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void liveStream_asUser_is403() throws Exception {
        mockMvc.perform(get("/api/tickets/stream").header("Authorization", bearer("user")))
                .andExpect(status().isForbidden());
    }

    @Test
    void liveStream_asAdmin_opensEventStream() throws Exception {
        mockMvc.perform(get("/api/tickets/stream").header("Authorization", bearer("admin")))
                .andExpect(status().isOk())
                .andExpect(request().asyncStarted())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM));
    }
}
