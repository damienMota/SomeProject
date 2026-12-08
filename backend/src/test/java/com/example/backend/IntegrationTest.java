package com.example.backend;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.annotation.AliasFor;
import org.springframework.kafka.test.context.EmbeddedKafka;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Starts the full application for a test with an in-memory H2 database, a dummy JWT key
 * and an in-process Kafka broker, so tests need no MySQL or Kafka running.
 *
 * Properties set here outrank environment variables, so this holds even inside the docker
 * compose containers, where SPRING_DATASOURCE_*, JWT_SECRET and SPRING_KAFKA_BOOTSTRAP_SERVERS
 * point at the real services.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = {
        // A separate in-memory database per Spring context. Test contexts are cached and stay
        // alive together, each with its own embedded Kafka broker and OutboxRelay; with a shared
        // database, one context's relay could send another context's outbox rows to the wrong broker.
        "spring.datasource.url=jdbc:h2:mem:testdb-${random.uuid};DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "jwt.secret=test-only-jwt-secret-not-used-anywhere-real-0123456789",
        "spring.kafka.bootstrap-servers=${spring.embedded.kafka.brokers}"
})
@EmbeddedKafka
public @interface IntegrationTest {

    @AliasFor(annotation = SpringBootTest.class, attribute = "webEnvironment")
    SpringBootTest.WebEnvironment webEnvironment() default SpringBootTest.WebEnvironment.MOCK;
}
