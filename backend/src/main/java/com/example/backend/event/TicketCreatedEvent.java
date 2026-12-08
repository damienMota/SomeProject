package com.example.backend.event;

/**
 * Published to Kafka every time a ticket is saved.
 *
 * Plain strings and numbers only (date as "YYYY-MM-DD", createdAt as ISO-8601), so the
 * JSON is easy to read for any consumer, in any language, without shared Java classes.
 */
public record TicketCreatedEvent(
        Long ticketId,
        String name,
        String description,
        String date,
        String createdBy,
        String createdAt
) {
}
