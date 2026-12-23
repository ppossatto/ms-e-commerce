package com.ppossatto.notifications.fake;

import org.springframework.boot.grpc.client.autoconfigure.GrpcChannelFactoryCustomizer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.grpc.client.InProcessGrpcChannelFactory;

/**
 * Allows "in-process:NAME" as the target of a channel in spring.grpc.client.channel.
 * Spring Boot reads those properties only for network channels.
 */
@TestConfiguration(proxyBeanMethods = false)
public class InProcessChannels {

    @Bean
    GrpcChannelFactoryCustomizer inProcessTargets(Environment environment) {
        return factory -> {
            if (factory instanceof InProcessGrpcChannelFactory inProcess) {
                inProcess.setVirtualTargets(channel ->
                        environment.getProperty("spring.grpc.client.channel." + channel + ".target", channel));
            }
        };
    }
}
