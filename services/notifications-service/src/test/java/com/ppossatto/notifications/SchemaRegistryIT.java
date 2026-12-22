package com.ppossatto.notifications;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.ppossatto.events.probe.v1.ProbeLine;
import com.ppossatto.events.probe.v1.ProbeStatus;
import com.ppossatto.events.probe.v1.SchemaChecked;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/**
 * Checks the messaging configuration of application.yaml against a real broker and registry:
 * wire format, schema lookup without auto-registration, and the compatibility rule.
 *
 * <p>The registered schema is the output of "scripts/avro-registry.py normalize" for the probe
 * schema in src/test/avro, so this test also proves that schemas registered by the script are
 * found by the serializer.
 */
@SpringBootTest
@Import({TestcontainersConfiguration.class, MessagingTestcontainersConfiguration.class})
class SchemaRegistryIT {

    private static final String TOPIC = "probe.schema-checked.v1";
    private static final String SUBJECT = TOPIC + "-value";
    private static final byte MAGIC_BYTE = 0x00;

    @Autowired
    KafkaTemplate<String, Object> kafkaTemplate;

    @Autowired
    ConsumerFactory<String, Object> consumerFactory;

    @Value("${SCHEMA_REGISTRY_URL}")
    String registryUrl;

    RestClient registry;
    String schema;
    int schemaId;

    @BeforeEach
    void registerSchema() throws IOException {
        registry = RestClient.create(registryUrl.replace("/apis/registry/v3", "/apis/ccompat/v7"));
        schema = new ClassPathResource("avro/probe.schema-checked.v1.registered.json")
                .getContentAsString(StandardCharsets.UTF_8);
        schemaId = register(schema);
    }

    @Test
    void publishesInConfluentWireFormat() throws Exception {
        RecordMetadata sent = publish(event());

        ConsumerFactory<String, byte[]> rawFactory = new DefaultKafkaConsumerFactory<>(
                consumerFactory.getConfigurationProperties(), new StringDeserializer(), new ByteArrayDeserializer());
        ByteBuffer payload = ByteBuffer.wrap(read(rawFactory, sent));

        assertThat(payload.get()).isEqualTo(MAGIC_BYTE);
        int id = payload.getInt();
        assertThat(id).isEqualTo(schemaId);
        assertThat(registry.get().uri("/schemas/ids/{id}", id).retrieve().body(String.class))
                .contains("SchemaChecked");
    }

    @Test
    void readsBackTheSameEvent() throws Exception {
        SchemaChecked event = event();

        RecordMetadata sent = publish(event);

        assertThat(read(consumerFactory, sent)).isEqualTo(event);
    }

    @Test
    void rejectsIncompatibleSchema() {
        // A new field without a default: consumers could not read the events already published.
        String breaking =
                schema.replaceFirst("\"fields\": \\[", "\"fields\": [{\"name\": \"added\", \"type\": \"int\"}, ");
        assertThat(breaking).isNotEqualTo(schema);

        assertThatThrownBy(() -> register(breaking)).isInstanceOf(HttpClientErrorException.Conflict.class);
    }

    private int register(String content) {
        Map<?, ?> response = registry.post()
                .uri("/subjects/{subject}/versions", SUBJECT)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("schema", content, "schemaType", "AVRO"))
                .retrieve()
                .body(Map.class);
        return ((Number) response.get("id")).intValue();
    }

    private RecordMetadata publish(SchemaChecked event) throws Exception {
        return kafkaTemplate
                .send(TOPIC, event.getEventId().toString(), event)
                .get()
                .getRecordMetadata();
    }

    private static <V> V read(ConsumerFactory<String, V> factory, RecordMetadata sent) {
        TopicPartition partition = new TopicPartition(sent.topic(), sent.partition());
        try (Consumer<String, V> consumer = factory.createConsumer("schema-registry-it", null)) {
            consumer.assign(List.of(partition));
            consumer.seek(partition, sent.offset());
            var records = consumer.poll(Duration.ofSeconds(20)).records(partition);
            assertThat(records).isNotEmpty();
            return records.getFirst().value();
        }
    }

    private static SchemaChecked event() {
        ProbeLine line = ProbeLine.newBuilder().setSku("SKU-1").setQuantity(2).build();
        return SchemaChecked.newBuilder()
                .setEventId(UUID.randomUUID())
                .setOccurredAt(Instant.now().truncatedTo(ChronoUnit.MILLIS))
                .setReference("order")
                .setAmountCents(1999)
                .setStatus(ProbeStatus.OPEN)
                .setLines(List.of(line))
                .setMainLine(line)
                .setLabels(Map.of("source", "test"))
                .build();
    }
}
