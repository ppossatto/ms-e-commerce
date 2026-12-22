package com.ppossatto.notifications;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.kafka.KafkaContainer;

/** Kafka + schema registry. Import it only in the tests that use messaging: it takes a while to start. */
@TestConfiguration(proxyBeanMethods = false)
public class MessagingTestcontainersConfiguration {

    private static final int API_PORT = 8080;
    private static final int MANAGEMENT_PORT = 9000;

    @Bean
    @ServiceConnection
    KafkaContainer kafka() {
        return new KafkaContainer("apache/kafka:4.4.0");
    }

    /** Same version and rule as infra/compose.yaml, with the in-memory storage. */
    @Bean
    GenericContainer<?> schemaRegistry() {
        return new GenericContainer<>("apicurio/apicurio-registry:3.4.0")
                .withEnv("APICURIO_RULES_GLOBAL_COMPATIBILITY", "BACKWARD_TRANSITIVE")
                .withExposedPorts(API_PORT, MANAGEMENT_PORT)
                .waitingFor(Wait.forHttp("/health/ready").forPort(MANAGEMENT_PORT));
    }

    @Bean
    DynamicPropertyRegistrar schemaRegistryUrl(GenericContainer<?> schemaRegistry) {
        return registry -> registry.add(
                "SCHEMA_REGISTRY_URL",
                () -> "http://%s:%d/apis/registry/v3"
                        .formatted(schemaRegistry.getHost(), schemaRegistry.getMappedPort(API_PORT)));
    }
}
