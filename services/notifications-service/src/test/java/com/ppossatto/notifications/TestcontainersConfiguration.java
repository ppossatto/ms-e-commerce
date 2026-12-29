package com.ppossatto.notifications;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        // The user has the name of the schema, as in the real database: plain SQL finds the tables
        return new PostgreSQLContainer("postgres:18-alpine").withUsername("notifications_svc");
    }
}
