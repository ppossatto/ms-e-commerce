package com.ppossatto.notifications.config;

import org.apache.avro.util.ClassSecurityValidator;
import org.springframework.context.annotation.Configuration;

/** Avro only loads classes from trusted packages: trust the events generated from contracts/avro. */
@Configuration
public class AvroConfig {

    private static final String EVENTS_PACKAGE = "com.ppossatto.events.";

    AvroConfig() {
        ClassSecurityValidator.setGlobal(ClassSecurityValidator.composite(
                ClassSecurityValidator.DEFAULT, type -> type.getName().startsWith(EVENTS_PACKAGE)));
    }
}
