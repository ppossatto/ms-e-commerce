package com.ppossatto.notifications.config;

import io.micrometer.observation.ObservationPredicate;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.logback.appender.v1_0.OpenTelemetryAppender;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.observation.ServerRequestObservationContext;

/** Traces, metrics and logs (ADR 0015). Spring Boot configures the rest from application.yaml. */
@Configuration(proxyBeanMethods = false)
public class ObservabilityConfig {

    /** Connects the OTEL appender of logback-spring.xml. The lines logged before this point are sent too. */
    @Bean
    InitializingBean openTelemetryAppenderInstaller(OpenTelemetry openTelemetry) {
        return () -> OpenTelemetryAppender.install(openTelemetry);
    }

    /** Prometheus and the health checks call the actuator all the time: no traces or HTTP metrics for them. */
    @Bean
    ObservationPredicate ignoreActuatorRequests() {
        return (name, context) -> !(context instanceof ServerRequestObservationContext request
                && request.getCarrier().getRequestURI().startsWith("/actuator"));
    }
}
