package com.ppossatto.notifications.config;

import com.ppossatto.notifications.adapter.in.error.ErrorReporter;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.RetryListener;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.util.backoff.ExponentialBackOff;
import org.springframework.util.backoff.FixedBackOff;

/**
 * What happens with an event that fails (ADR 0008). The same in every service.
 *
 * <ul>
 *   <li>A dependency is down: the event waits, and is tried again until it works.
 *   <li>Anything else: three tries, and then it goes to the dead letter topic, with an alert.
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
public class KafkaErrorConfig {

    static final String DEAD_LETTER_SUFFIX = ".dlt";

    @Bean
    CommonErrorHandler kafkaErrorHandler(
            ProducerFactory<Object, Object> producers, ErrorReporter errors, MeterRegistry metrics) {
        // No partition: the dead letter topic can have a different number of them
        DeadLetterPublishingRecoverer deadLetters = new DeadLetterPublishingRecoverer(
                deadLetterTemplate(producers),
                (event, error) -> new TopicPartition(event.topic() + DEAD_LETTER_SUFFIX, -1));

        DefaultErrorHandler handler = new DefaultErrorHandler(deadLetters, new FixedBackOff(1_000, 2));
        // An event that cannot be read may only need the schema registry to come back
        handler.removeClassification(DeserializationException.class);
        handler.setBackOffFunction((event, error) ->
                ErrorReporter.findDependency(error).isPresent() ? untilItWorks() : null); // null: the three tries
        handler.setRetryListeners(new Report(errors, metrics));
        return handler;
    }

    /** At most 30 seconds between two tries: with more, the alert of the dependency would stop while it is down. */
    private static ExponentialBackOff untilItWorks() {
        ExponentialBackOff backOff = new ExponentialBackOff(1_000, 2);
        backOff.setMaxInterval(30_000);
        return backOff;
    }

    private static KafkaTemplate<Object, Object> deadLetterTemplate(ProducerFactory<Object, Object> producers) {
        return new KafkaTemplate<>(
                producers, Map.of(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, DeadLetterSerializer.class));
    }

    private static class Report implements RetryListener {

        private static final Logger LOG = LoggerFactory.getLogger(KafkaErrorConfig.class);

        private final ErrorReporter errors;
        private final Counter deadLetters;

        Report(ErrorReporter errors, MeterRegistry metrics) {
            this.errors = errors;
            // It exists with 0 from the start: Prometheus does not see the first increase of a new one
            this.deadLetters = metrics.counter("kafka.dead.letters");
        }

        @Override
        public void failedDelivery(ConsumerRecord<?, ?> event, Exception error, int attempt) {
            if (ErrorReporter.findDependency(error).isPresent()) {
                errors.report(error);
            }
        }

        @Override
        public void recovered(ConsumerRecord<?, ?> event, Exception error) {
            deadLetters.increment();
            LOG.error(
                    "Event sent to the dead letter topic: topic={} partition={} offset={} key={}",
                    event.topic(),
                    event.partition(),
                    event.offset(),
                    event.key(),
                    error);
        }
    }
}
