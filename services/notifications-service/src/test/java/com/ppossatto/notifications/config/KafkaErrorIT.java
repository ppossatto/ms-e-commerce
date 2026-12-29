package com.ppossatto.notifications.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.ppossatto.events.probe.v1.ProbeStatus;
import com.ppossatto.events.probe.v1.SchemaChecked;
import com.ppossatto.notifications.MessagingTestcontainersConfiguration;
import com.ppossatto.notifications.TestcontainersConfiguration;
import com.ppossatto.notifications.domain.model.DependencyException;
import com.ppossatto.notifications.domain.model.DependencyException.Kind;
import io.micrometer.core.instrument.MeterRegistry;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.core.ProducerFactory;
import org.springframework.web.client.RestClient;

/** The events that fail (KafkaErrorConfig), with a real broker and registry. */
@SpringBootTest(properties = "spring.kafka.listener.auto-startup=true")
@Import({
    TestcontainersConfiguration.class,
    MessagingTestcontainersConfiguration.class,
    KafkaErrorIT.ExampleListener.class
})
class KafkaErrorIT {

    private static final String TOPIC = "probe.schema-checked.v1";
    private static final String DEAD_LETTERS = TOPIC + ".dlt";
    private static final Duration LIMIT = Duration.ofSeconds(60);

    @Autowired
    KafkaTemplate<String, Object> kafka;

    @Autowired
    ProducerFactory<String, Object> producers;

    @Autowired
    ConsumerFactory<String, Object> consumers;

    @Autowired
    ExampleListener listener;

    @Autowired
    MeterRegistry metrics;

    @Value("${SCHEMA_REGISTRY_URL}")
    String registryUrl;

    @BeforeEach
    void registerSchema() throws Exception {
        String schema = new ClassPathResource("avro/probe.schema-checked.v1.registered.json")
                .getContentAsString(StandardCharsets.UTF_8);
        RestClient.create(registryUrl.replace("/apis/registry/v3", "/apis/ccompat/v7"))
                .post()
                .uri("/subjects/{subject}/versions", TOPIC + "-value")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("schema", schema, "schemaType", "AVRO"))
                .retrieve()
                .toBodilessEntity();
    }

    @Test
    void anEventWaitsForADependencyThatIsDown() {
        double before = deadLetterCount();

        publish("dependency");

        // Three failures, one more than the limit of any other error
        await().atMost(LIMIT)
                .untilAsserted(() -> assertThat(listener.triesOf("dependency")).isEqualTo(4));
        publish("after the dependency");
        await().atMost(LIMIT)
                .untilAsserted(() ->
                        assertThat(listener.triesOf("after the dependency")).isEqualTo(1));
        assertThat(deadLetterCount()).isEqualTo(before);
    }

    @Test
    void anyOtherErrorGoesToTheDeadLetterTopicAfterThreeTries() {
        double before = deadLetterCount();

        String payload = publish("bug");
        publish("after the bug");

        await().atMost(LIMIT)
                .untilAsserted(
                        () -> assertThat(listener.triesOf("after the bug")).isEqualTo(1));
        assertThat(listener.triesOf("bug")).isEqualTo(3);
        assertThat(deadLetterCount()).isEqualTo(before + 1);
        // The same bytes: the event can be sent to its topic again
        await().atMost(LIMIT)
                .untilAsserted(() -> assertThat(payloadsOf(DEAD_LETTERS)).contains(payload));
    }

    @Test
    void anEventThatCannotBeReadGoesToTheDeadLetterTopicAsItArrived() {
        double before = deadLetterCount();

        new KafkaTemplate<>(producers, Map.of(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class))
                .send(TOPIC, "unreadable".getBytes(StandardCharsets.UTF_8))
                .join();

        await().atMost(LIMIT).untilAsserted(() -> assertThat(deadLetterCount()).isEqualTo(before + 1));
        await().atMost(LIMIT)
                .untilAsserted(() -> assertThat(payloadsOf(DEAD_LETTERS))
                        .contains(HexFormat.of().formatHex("unreadable".getBytes(StandardCharsets.UTF_8))));
    }

    private double deadLetterCount() {
        return metrics.get("kafka.dead.letters").counter().count();
    }

    /** The key is always the same, so all the events are in one partition and keep their order. */
    private String publish(String reference) {
        SchemaChecked event = SchemaChecked.newBuilder()
                .setEventId(UUID.randomUUID())
                .setOccurredAt(Instant.now().truncatedTo(ChronoUnit.MILLIS))
                .setReference(reference)
                .setStatus(ProbeStatus.OPEN)
                .setLines(List.of())
                .build();
        var sent = kafka.send(TOPIC, "key", event).join().getRecordMetadata();
        return payloadsOf(TOPIC).get((int) sent.offset());
    }

    /** All the messages of a topic with one partition, in hexadecimal. */
    private List<String> payloadsOf(String topic) {
        TopicPartition partition = new TopicPartition(topic, 0);
        var raw = new DefaultKafkaConsumerFactory<>(
                consumers.getConfigurationProperties(), new StringDeserializer(), new ByteArrayDeserializer());
        List<String> payloads = new ArrayList<>();
        try (Consumer<String, byte[]> consumer = raw.createConsumer("kafka-error-it-reader", null)) {
            consumer.assign(List.of(partition));
            consumer.seekToBeginning(List.of(partition));
            long end = consumer.endOffsets(List.of(partition)).get(partition);
            while (consumer.position(partition) < end) {
                consumer.poll(Duration.ofSeconds(1))
                        .forEach(message -> payloads.add(HexFormat.of().formatHex(message.value())));
            }
        }
        return payloads;
    }

    static class ExampleListener {

        private final List<String> received = new CopyOnWriteArrayList<>();

        @KafkaListener(topics = TOPIC, groupId = "kafka-error-it")
        void on(SchemaChecked event) {
            String reference = event.getReference();
            received.add(reference);
            if (reference.equals("dependency") && triesOf(reference) <= 3) {
                throw new DependencyException("example", Kind.UNAVAILABLE, null);
            }
            if (reference.equals("bug")) {
                throw new IllegalStateException("bug");
            }
        }

        long triesOf(String reference) {
            return received.stream().filter(reference::equals).count();
        }
    }
}
