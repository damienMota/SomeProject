package com.example.backend.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaConfig {

    /**
     * Created on startup if it doesn't exist.
     * 3 partitions: events with the same key (ticket id) always go to the same partition,
     * so they stay in order, while different tickets can be processed in parallel.
     * 1 replica: there is only one broker in docker compose. Production would use 3.
     */
    @Bean
    public NewTopic ticketCreatedTopic(@Value("${app.kafka.topics.ticket-created}") String topic) {
        return TopicBuilder.name(topic)
                .partitions(3)
                .replicas(1)
                .build();
    }
}
