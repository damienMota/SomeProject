package com.example.backend.service;

import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import javax.crypto.SecretKey;

import static org.junit.jupiter.api.Assertions.*;

class JwtTokenProviderTest {

    private JwtTokenProvider jwtTokenProvider;

    @BeforeEach
    void setUp() {
        jwtTokenProvider = new JwtTokenProvider();

        // manually set the secret key (since we're not using Spring injection here)
        String testSecret = "my-very-secret-and-secure-jwt-key-for-testing-12345";
        SecretKey key = Keys.hmacShaKeyFor(testSecret.getBytes());
        jwtTokenProvider.setSecretKey(key);
    }

    @Test
    void testGenerateToken_shouldReturnValidToken() {
        String token = jwtTokenProvider.generateToken("testuser", "user");
        assertNotNull(token);
        assertFalse(token.isEmpty());
    }

    @Test
    void testGetUsernameFromToken_shouldExtractCorrectUsername() {
        String username = "testuser";
        String token = jwtTokenProvider.generateToken(username, "admin");

        String extractedUsername = jwtTokenProvider.getUsernameFromToken(token);
        assertEquals(username, extractedUsername);
    }

    @Test
    void testValidateToken_shouldReturnTrueForValidToken() {
        String token = jwtTokenProvider.generateToken("validuser", "user");
        assertTrue(jwtTokenProvider.validateToken(token));
    }

    @Test
    void testValidateToken_shouldReturnFalseForInvalidToken() {
        String invalidToken = "this.is.not.a.valid.token";
        assertFalse(jwtTokenProvider.validateToken(invalidToken));
    }

    @Test
    void testGetAuthentication() {
        String username = "testuser";
        String token = jwtTokenProvider.generateToken(username, "admin");

        Authentication authentication = jwtTokenProvider.getAuthentication(token);
        assertNotNull(authentication);
        assertTrue(authentication instanceof UsernamePasswordAuthenticationToken);
        assertEquals(username, authentication.getName());
    }

    @Test
    void roleClaim_becomesSpringAuthority() {
        String token = jwtTokenProvider.generateToken("boss@example.com", "admin");

        Authentication authentication = jwtTokenProvider.getAuthentication(token);
        assertEquals(1, authentication.getAuthorities().size());
        assertEquals("ROLE_ADMIN", authentication.getAuthorities().iterator().next().getAuthority());
    }

    @Test
    void expiredToken_isRejected() {
        jwtTokenProvider.setExpirationMs(-1_000); // already expired when issued
        String token = jwtTokenProvider.generateToken("late@example.com", "user");

        assertFalse(jwtTokenProvider.validateToken(token));
    }

    @Test
    void tokenSignedWithDifferentKey_isRejected() {
        JwtTokenProvider attacker = new JwtTokenProvider();
        attacker.setSecretKey(Keys.hmacShaKeyFor("a-completely-different-secret-key-0123456789".getBytes()));
        String forged = attacker.generateToken("admin@example.com", "admin");

        assertFalse(jwtTokenProvider.validateToken(forged));
    }
}


