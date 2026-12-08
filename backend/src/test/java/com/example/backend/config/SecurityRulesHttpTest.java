package com.example.backend.config;

import com.example.backend.service.JwtTokenProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Same access rules as SecurityRulesTest, but over real HTTP against an embedded server.
 *
 * MockMvc skips the servlet container's error handling (the internal forward to /error),
 * which once turned a correct 403 into a 401 in the running app while MockMvc tests still
 * passed. These tests go through Tomcat, so they catch that class of bug.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "jwt.secret=test-only-jwt-secret-not-used-anywhere-real-0123456789"
})
class SecurityRulesHttpTest {

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    private ResponseEntity<String> getTickets(String role) {
        HttpHeaders headers = new HttpHeaders();
        if (role != null) {
            headers.setBearerAuth(jwtTokenProvider.generateToken(role + "@example.com", role));
        }
        return rest.exchange("/api/get-tickets", HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }

    @Test
    void userListingTickets_overHttp_is403NotLoginError() {
        assertEquals(HttpStatus.FORBIDDEN, getTickets("user").getStatusCode());
    }

    @Test
    void anonymousListingTickets_overHttp_is401() {
        assertEquals(HttpStatus.UNAUTHORIZED, getTickets(null).getStatusCode());
    }

    @Test
    void adminListingTickets_overHttp_is200() {
        assertEquals(HttpStatus.OK, getTickets("admin").getStatusCode());
    }
}
