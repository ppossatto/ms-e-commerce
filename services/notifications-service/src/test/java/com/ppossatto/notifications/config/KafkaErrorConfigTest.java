package com.ppossatto.notifications.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.ppossatto.notifications.adapter.in.error.ErrorReporter;
import io.apicurio.registry.serde.avro.AvroKafkaDeserializer;
import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.apache.kafka.common.serialization.Deserializer;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.core.log.LogAccessor;
import org.springframework.kafka.support.KafkaUtils;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.SerializationUtils;

class KafkaErrorConfigTest {

    /** The first byte is the format, and the next four the id of the schema (ADR 0013). */
    @ParameterizedTest
    @CsvSource({"0, true", "9, false"})
    void onlyARegistryThatDoesNotAnswerIsADependencyThatIsDown(byte format, boolean registryIsNeeded) {
        Deserializer<Object> avro = new AvroKafkaDeserializer<>();
        avro.configure(
                Map.of(
                        "apicurio.registry.url", "http://localhost:1/apis/registry/v3", // nobody is there
                        "apicurio.registry.headers.enabled", false,
                        "apicurio.registry.use-id", "contentId"),
                false);

        DeserializationException error = read(avro, new byte[] {format, 0, 0, 0, 1, 2});

        assertThat(ErrorReporter.findDependency(error).isPresent()).isEqualTo(registryIsNeeded);
    }

    /** Spring Kafka carries the error in a header, from the deserializer to the error handler. */
    private static DeserializationException read(Deserializer<Object> deserializer, byte[] payload) {
        var headers = new RecordHeaders();
        try (var safe = new ErrorHandlingDeserializer<>(deserializer)) {
            safe.deserialize("topic", headers, payload);
        }
        var event = new ConsumerRecord<>("topic", 0, 0, "key", null);
        headers.forEach(event.headers()::add);
        return SerializationUtils.getExceptionFromHeader(
                event, KafkaUtils.VALUE_DESERIALIZER_EXCEPTION_HEADER, new LogAccessor(KafkaErrorConfigTest.class));
    }
}
