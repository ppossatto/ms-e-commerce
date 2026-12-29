package com.ppossatto.notifications.config;

import io.apicurio.registry.serde.avro.AvroKafkaSerializer;
import java.util.Map;
import org.apache.kafka.common.header.Headers;
import org.apache.kafka.common.serialization.Serializer;

/**
 * Value of a dead letter. An event that could not be read is sent as it arrived. Any other is written again with the
 * schema of its original topic, because the dead letter topics have no schema of their own.
 */
public class DeadLetterSerializer implements Serializer<Object> {

    private final Serializer<Object> avro = new AvroKafkaSerializer<>();

    @Override
    public void configure(Map<String, ?> configs, boolean isKey) {
        avro.configure(configs, isKey);
    }

    @Override
    public byte[] serialize(String topic, Object event) {
        return serialize(topic, null, event);
    }

    @Override
    public byte[] serialize(String topic, Headers headers, Object event) {
        if (event instanceof byte[] unread) {
            return unread;
        }
        return avro.serialize(topic.replace(KafkaErrorConfig.DEAD_LETTER_SUFFIX, ""), headers, event);
    }

    @Override
    public void close() {
        avro.close();
    }
}
