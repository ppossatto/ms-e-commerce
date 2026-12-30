package com.ppossatto.customer.local;

import com.ppossatto.customer.CustomerApplication;
import org.springframework.boot.SpringApplication;

/**
 * Runs the service locally with the test classpath (WireMock and gRPC fakes available).
 *   mvn spring-boot:test-run -Dspring-boot.run.profiles=local
 */
public class LocalApplication {

    static void main(String[] args) {
        SpringApplication.from(CustomerApplication::main)
                .with(LocalWireMockConfiguration.class, LocalFakesConfiguration.class)
                .run(args);
    }
}
