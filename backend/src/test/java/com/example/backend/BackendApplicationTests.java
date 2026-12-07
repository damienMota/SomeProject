package com.example.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// Properties set here outrank environment variables, so the test always uses the
// in-memory H2 database and a dummy JWT key, even inside the docker compose
// containers where SPRING_DATASOURCE_* and JWT_SECRET point at the real services.
@SpringBootTest(properties = {
		"spring.datasource.url=jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
		"spring.datasource.username=sa",
		"spring.datasource.password=",
		"spring.datasource.driver-class-name=org.h2.Driver",
		"jwt.secret=test-only-jwt-secret-not-used-anywhere-real-0123456789"
})
class BackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
