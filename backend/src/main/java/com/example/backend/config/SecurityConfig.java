package com.example.backend.config;

import com.example.backend.service.CustomUserDetailsService;
import com.example.backend.service.JwtAuthenticationFilter;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Autowired
    private CustomUserDetailsService customUserDetailsService;

    @Autowired
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public DaoAuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
        authProvider.setUserDetailsService(customUserDetailsService);
        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    /**
     * Who may call what:
     *   POST /api/auth/login        everyone
     *   GET  /actuator/health/**    everyone (Kubernetes health probes)
     *   POST /api/newticket/create  any logged-in user (ADMIN or USER)
     *   GET  ticket lists           ADMIN only
     *   GET  /api/tickets/stream    ADMIN only (live updates via Server-Sent Events)
     *   anything else               must be logged in
     *
     * No token, or an expired/invalid one, gets 401 Unauthorized (the frontend then sends the
     * user back to the login page). A valid token without the right role gets 403 Forbidden.
     */
    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                .csrf(csrf -> csrf.disable()) // safe: no cookies/sessions, every request carries a bearer token
                // Apply the CORS rules from WebConfig to security responses too (e.g. 401/403)
                .cors(Customizer.withDefaults())
                // JWTs make the API stateless: never create an HTTP session
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Read the "Authorization: Bearer <token>" header so logged-in requests are recognised
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .authenticationProvider(authenticationProvider())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/**").permitAll()
                        // Spring Boot renders 401/403 bodies via an internal forward to /error. That
                        // forward skips the JWT filter, so if /error required login a 403 would turn into 401.
                        .requestMatchers("/error").permitAll()
                        // Kubernetes liveness/readiness probes call these without a token
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/actuator/health/**").permitAll()
                        // Streaming responses (SSE) finish on an internal ASYNC dispatch that also skips the
                        // JWT filter. The original request was already authorized, so let that dispatch through.
                        .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/newticket/create").hasAnyRole("ADMIN", "USER")
                        .requestMatchers(HttpMethod.GET, "/api/get-tickets", "/api/newticket", "/api/tickets/stream").hasRole("ADMIN")
                        .anyRequest().authenticated()
                )
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
                );
        return http.build();
    }
}



