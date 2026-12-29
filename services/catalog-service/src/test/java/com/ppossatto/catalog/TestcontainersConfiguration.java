package com.ppossatto.catalog;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        // The user has the name of the schema, as in the real database: plain SQL finds the tables
        return new PostgreSQLContainer("postgres:18-alpine").withUsername("catalog_svc");
    }

    /** Without it, the tests would write in the Valkey of the local environment. */
    @Bean
    @ServiceConnection(name = "redis") // Spring Boot does not recognize the image by itself
    GenericContainer<?> valkey() {
        return new GenericContainer<>("valkey/valkey:9.1-alpine").withExposedPorts(6379);
    }
}
